package com.pokedex.pricing;

import com.pokedex.catalog.sync.CatalogSyncService;
import com.pokedex.signals.MetricsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * The nightly price capture: refresh prices from upstream, then record the day.
 *
 * <p>Order matters and is the whole point of this class existing. Snapshotting before
 * the refresh would store yesterday's numbers under today's date — a silent one-day lag
 * baked permanently into the history every trend signal is later computed from.
 */
@Component
public class PriceSnapshotJob {

    private static final Logger log = LoggerFactory.getLogger(PriceSnapshotJob.class);

    private final CatalogSyncService catalogSync;
    private final PriceSnapshotService snapshots;
    private final MetricsService metrics;
    private final boolean enabled;

    public PriceSnapshotJob(CatalogSyncService catalogSync,
                            PriceSnapshotService snapshots,
                            MetricsService metrics,
                            @Value("${pricing.snapshot.enabled:true}") boolean enabled) {
        this.catalogSync = catalogSync;
        this.snapshots = snapshots;
        this.metrics = metrics;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${pricing.snapshot.cron}")
    public void nightlyCapture() {
        if (!enabled) {
            return;
        }
        run();
    }

    /**
     * Refreshes then captures. Exposed so a missed night can be run by hand.
     *
     * <p>If the refresh fails the capture still runs: a day recorded from slightly stale
     * prices is far better than a hole in the series, because gaps break every moving
     * average and slope computed across them.
     */
    public int run() {
        LocalDate today = LocalDate.now();
        try {
            catalogSync.sync();
        } catch (RuntimeException e) {
            log.error("Price refresh failed before the {} snapshot; capturing current prices anyway", today, e);
        }
        int rows = snapshots.captureAll(today);

        // Metrics are derived from the history that was just extended, so they must be
        // recomputed after it — never before, or the board would spend all day showing
        // scores computed from a series missing its newest point.
        try {
            metrics.recompute();
        } catch (RuntimeException e) {
            log.error("Metrics recompute failed after the {} snapshot; the board will show "
                    + "yesterday's scores until the next run", today, e);
        }
        return rows;
    }
}
