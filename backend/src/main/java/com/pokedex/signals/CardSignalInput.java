package com.pokedex.signals;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Everything a scorer is allowed to see about one card printing.
 *
 * <p>The statistics are computed in SQL over {@code price_snapshot} — window functions
 * beat pulling millions of rows into the JVM to average them. Scorers receive the
 * finished aggregates so their logic stays pure arithmetic on a record, which is what
 * makes them testable against synthetic series with known shapes.
 *
 * <p>Every field except the identifiers is nullable, and that is load-bearing: on day
 * one almost all of them are null. A scorer that cannot compute must say so rather
 * than inventing a zero.
 */
public record CardSignalInput(
        String cardId,
        String printingCode,
        String sourceCode,

        /* Latest observed price, from our own snapshots. */
        BigDecimal currentPrice,

        /* Highest observed price in the trailing window. */
        BigDecimal peak90,
        BigDecimal peak180,

        BigDecimal ma7,
        BigDecimal ma30,
        BigDecimal ma90,

        /* Least-squares slope over the window, as fraction of mean price per day. */
        BigDecimal slope30,
        BigDecimal slope90,

        /* Standard deviation over mean — comparable across price levels. */
        BigDecimal volatility,

        /* (high - low) / mid for the current quote. Wide means the price is noise. */
        BigDecimal spreadRatio,

        /*
         * Cardmarket's own rolling averages. The reason the engine can say anything at
         * all before we have accumulated history: these arrive already computed.
         */
        BigDecimal avg7,
        BigDecimal avg30,

        /* Median percent change across the card's set, for relative strength. */
        BigDecimal setMedianChange30,
        /* This card's own percent change over the same window. */
        BigDecimal change30,

        String rarity,
        BigDecimal printingScarcityWeight,
        LocalDate setReleaseDate,

        /* Distinct days of our own history behind all of the above. */
        int observedDays) {
}
