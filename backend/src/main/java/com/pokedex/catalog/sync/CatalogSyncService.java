package com.pokedex.catalog.sync;

import com.pokedex.catalog.CardRepository;
import com.pokedex.catalog.CardSetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Pulls the pokemontcg.io catalog into the local database.
 *
 * <p>Deliberately not transactional: it delegates to {@link CatalogPageWriter}, which
 * commits page by page. A sync is a multi-minute crawl over an external API, and
 * partial progress is worth keeping when it fails halfway.
 */
@Service
public class CatalogSyncService {

    private static final Logger log = LoggerFactory.getLogger(CatalogSyncService.class);

    private final PokemonTcgClient client;
    private final CatalogPageWriter writer;
    private final CardRepository cards;
    private final CardSetRepository sets;
    private final boolean scheduledSyncEnabled;

    /**
     * A full sync takes minutes. This guard makes a concurrent request a no-op rather
     * than letting two crawls fight over the same rows — the scheduled job racing an
     * impatient click on "Sync now" is the realistic collision.
     */
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicReference<SyncResult> lastResult = new AtomicReference<>();
    private final AtomicReference<String> lastError = new AtomicReference<>();

    public CatalogSyncService(PokemonTcgClient client,
                              CatalogPageWriter writer,
                              CardRepository cards,
                              CardSetRepository sets,
                              @Value("${catalog.sync.enabled:true}") boolean scheduledSyncEnabled) {
        this.client = client;
        this.writer = writer;
        this.cards = cards;
        this.sets = sets;
        this.scheduledSyncEnabled = scheduledSyncEnabled;
    }

    @Scheduled(cron = "${catalog.sync.cron}")
    public void scheduledSync() {
        if (!scheduledSyncEnabled) {
            return;
        }
        log.info("Starting scheduled catalog sync");
        try {
            sync();
        } catch (SyncAlreadyRunningException e) {
            // A manual sync is already in flight. Expected, not a problem — the weekly
            // refresh simply yields.
            log.info("Skipping scheduled catalog sync: one is already running");
        } catch (RuntimeException e) {
            // Nothing downstream depends on this thread, but log loudly: a stale
            // catalog is otherwise completely silent.
            log.error("Scheduled catalog sync failed", e);
        }
    }

    /**
     * Runs a sync on a virtual thread and returns immediately. The crawl outlasts any
     * sensible HTTP timeout, so callers poll {@link #status()} instead of waiting.
     *
     * <p>The running flag is claimed here, on the caller's thread, rather than inside
     * the worker: claiming it in the worker would let this method return a status
     * saying {@code running: false} for a sync that is about to start, and would let
     * two rapid clicks both pass the check.
     */
    public SyncStatus startAsync() {
        acquire();
        Thread.ofVirtual().name("catalog-sync").start(() -> {
            try {
                runSync();
            } catch (RuntimeException e) {
                log.error("Catalog sync failed", e);
                lastError.set(e.getMessage());
            } finally {
                running.set(false);
            }
        });
        return status();
    }

    /** Synchronous sync, used by the scheduler. Blocks for the length of the crawl. */
    public SyncResult sync() {
        acquire();
        try {
            return runSync();
        } finally {
            running.set(false);
        }
    }

    private void acquire() {
        if (!running.compareAndSet(false, true)) {
            throw new SyncAlreadyRunningException();
        }
    }

    /** Caller must hold the running flag. */
    private SyncResult runSync() {
        Instant started = Instant.now();
        lastError.set(null);

        int setCount = writer.writeSets(client.fetchAllSets());
        log.info("Synced {} sets", setCount);

        AtomicInteger cardCount = new AtomicInteger();
        PokemonTcgClient.CrawlOutcome outcome =
                client.streamAllCards(page -> cardCount.addAndGet(writer.writeCards(page)));

        Duration took = Duration.between(started, Instant.now());
        log.info("Catalog sync finished: {} sets, {} cards, {} skipped page(s) in {}s",
                setCount, cardCount.get(), outcome.failedPages().size(), took.toSeconds());

        SyncResult result = new SyncResult(setCount, cardCount.get(), outcome.failedPages().size(),
                took.toSeconds(), sets.count(), cards.count(), Instant.now());
        lastResult.set(result);
        return result;
    }

    public SyncStatus status() {
        return new SyncStatus(running.get(), lastResult.get(), lastError.get(), sets.count(), cards.count());
    }

    /**
     * Outcome of one sync run: what this pass touched, and the resulting totals.
     * {@code skippedPages} above zero means the catalog has gaps that another sync
     * will fill — writes are upserts, so re-running is always safe.
     */
    public record SyncResult(int setsSynced, int cardsSynced, int skippedPages, long tookSeconds,
                             long totalSets, long totalCards, Instant finishedAt) {
    }

    public record SyncStatus(boolean running, SyncResult lastResult, String lastError,
                             long totalSets, long totalCards) {
    }

    /** Thrown when a sync is requested while another is mid-flight; maps to 409. */
    public static class SyncAlreadyRunningException extends RuntimeException {
        public SyncAlreadyRunningException() {
            super("A catalog sync is already running");
        }
    }
}
