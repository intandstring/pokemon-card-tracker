package com.pokedex.catalog.sync;

import com.pokedex.catalog.sync.dto.PokemonTcgResponses.CardPage;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.CardPayload;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.SetPage;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.SetPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The single point of contact with pokemontcg.io. Everything the app knows about
 * cards enters through here, so this class owns paging, rate-limit backoff and the
 * optional API key — no other class should hold a URL for the upstream API.
 */
@Component
public class PokemonTcgClient {

    private static final Logger log = LoggerFactory.getLogger(PokemonTcgClient.class);

    // 5 attempts backing off 2s, 4s, 8s, 16s — 30s of patience per page. Tuned for the
    // observed failure mode: pokemontcg.io answers 500 (not 429) when it is throttling,
    // so a tight retry loop just burns the budget faster and fails anyway.
    private static final int MAX_ATTEMPTS = 5;

    /** Isolated bad pages are survivable; five in a row means the API is down. */
    private static final int MAX_CONSECUTIVE_PAGE_FAILURES = 5;

    private final RestClient http;
    private final PokemonTcgProperties props;

    public PokemonTcgClient(PokemonTcgProperties props) {
        this.props = props;

        // Built here rather than injected: this is the only outbound HTTP client in the
        // app, and it needs its own generous timeouts — a 250-card page over a slow link
        // legitimately takes tens of seconds, which is not a sane app-wide default.
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(15));
        requestFactory.setReadTimeout(props.timeout());

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(props.baseUrl())
                .requestFactory(requestFactory);
        if (props.hasApiKey()) {
            builder = builder.defaultHeader("X-Api-Key", props.apiKey());
        } else {
            log.warn("No POKEMONTCG_API_KEY set - the daily request budget is ~1000 instead of ~20000. "
                    + "A full catalog sync uses roughly 130 requests.");
        }
        this.http = builder.build();
    }

    /** Fetches every set. There are only a few hundred, so this is one or two pages. */
    public List<SetPayload> fetchAllSets() {
        List<SetPayload> all = new ArrayList<>();
        int page = 1;
        int totalCount;
        do {
            SetPage result = getWithRetry(
                    "/sets?page=%d&pageSize=%d&orderBy=id".formatted(page, props.pageSize()), SetPage.class);
            if (result == null || result.data() == null || result.data().isEmpty()) {
                break;
            }
            all.addAll(result.data());
            totalCount = result.totalCount();
            page++;
            pause();
        } while (all.size() < totalCount);
        return all;
    }

    /**
     * Streams the full card catalog page by page, handing each page to {@code consumer}
     * as it arrives. Streaming rather than returning a list keeps the whole catalog
     * (~20,500 cards as of July 2026) out of memory at once, and lets a failure
     * part-way through leave the pages that already succeeded persisted.
     *
     * <p>Ordered by id so page boundaries stay stable across the minutes the crawl
     * takes; without it, upstream reordering can duplicate or skip cards.
     *
     * <p>A page that still fails after every retry is <em>skipped</em>, not fatal.
     * pokemontcg.io intermittently answers 500 for a page that succeeds moments later
     * (most visibly when running without an API key), and losing one page of 250 cards
     * to a re-runnable gap beats throwing away the other 20,000. The returned outcome
     * names the gaps; because writes are upsert-shaped, simply syncing again fills them.
     */
    public CrawlOutcome streamAllCards(Consumer<List<CardPayload>> consumer) {
        List<Integer> failedPages = new ArrayList<>();
        int page = 1;
        int seen = 0;
        int consecutiveFailures = 0;
        // Unknown until a page comes back; the guards below stop the loop running away
        // in the meantime.
        int totalCount = Integer.MAX_VALUE;

        while (seen < totalCount) {
            CardPage result;
            try {
                result = getWithRetry(
                        "/cards?page=%d&pageSize=%d&orderBy=id".formatted(page, props.pageSize()), CardPage.class);
            } catch (CatalogSyncException e) {
                log.warn("Skipping card page {} after repeated upstream failures: {}", page, e.getMessage());
                failedPages.add(page);
                consecutiveFailures++;

                // Two distinct runaway risks, both fatal without these guards. If the
                // API is down from page one, totalCount is never learned and the loop
                // would grind through millions of pages; and even mid-crawl, an outage
                // should stop the sync rather than skip its way to the end burning 30s
                // of retries per page.
                if (consecutiveFailures >= MAX_CONSECUTIVE_PAGE_FAILURES) {
                    log.error("Giving up on the card crawl after {} consecutive page failures at page {}",
                            consecutiveFailures, page);
                    break;
                }

                // Assume a full page's worth so the loop still terminates against a
                // total learned from the pages we did manage to read.
                seen += props.pageSize();
                page++;
                pause();
                continue;
            }

            consecutiveFailures = 0;
            if (result == null || result.data() == null || result.data().isEmpty()) {
                break;
            }
            consumer.accept(result.data());
            seen += result.data().size();
            totalCount = result.totalCount();
            log.info("Fetched card page {} ({}/{})", page, seen, totalCount);
            page++;
            pause();
        }

        if (!failedPages.isEmpty()) {
            log.warn("Catalog crawl finished with {} skipped page(s): {}. Re-run the sync to fill the gaps.",
                    failedPages.size(), failedPages);
        }
        return new CrawlOutcome(page - 1, failedPages);
    }

    /** What a crawl managed to read, including the pages it had to give up on. */
    public record CrawlOutcome(int pagesAttempted, List<Integer> failedPages) {
    }

    private <T> T getWithRetry(String uri, Class<T> type) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return http.get().uri(uri).retrieve().body(type);
            } catch (RestClientException e) {
                last = e;
                if (!isRetryable(e) || attempt == MAX_ATTEMPTS) {
                    break;
                }
                // Exponential backoff (2s, 4s, 8s, 16s by default). Upstream limits are
                // per-minute, so waiting is the only thing that actually helps.
                long backoff = props.retryBackoffMs() << (attempt - 1);
                log.warn("Request to {} failed (attempt {}/{}), retrying in {}ms: {}",
                        uri, attempt, MAX_ATTEMPTS, backoff, e.getMessage());
                sleep(backoff);
            }
        }
        throw new CatalogSyncException("pokemontcg.io request failed: " + uri, last);
    }

    private boolean isRetryable(RestClientException e) {
        if (e instanceof HttpStatusCodeException status) {
            HttpStatusCode code = status.getStatusCode();
            return code.value() == 429 || code.is5xxServerError();
        }
        // Connection resets and read timeouts surface as ResourceAccessException.
        return e instanceof ResourceAccessException;
    }

    private void pause() {
        sleep(props.requestDelayMs());
    }

    private void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CatalogSyncException("Sync interrupted", e);
        }
    }
}
