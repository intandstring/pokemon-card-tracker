package com.pokedex.signals;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Test fixtures for {@link CardSignalInput}.
 *
 * <p>A builder rather than a 21-argument constructor call per test: each scorer reads a
 * handful of fields, and a test that spells out eighteen nulls to set two values hides
 * the shape it is actually describing. Everything defaults to null — which is also the
 * real day-one state — so a test sets only what it means to.
 */
final class SignalInputs {

    private BigDecimal currentPrice;
    private BigDecimal peak90;
    private BigDecimal peak180;
    private BigDecimal ma7;
    private BigDecimal ma30;
    private BigDecimal ma90;
    private BigDecimal slope30;
    private BigDecimal slope90;
    private BigDecimal volatility;
    private BigDecimal spreadRatio;
    private BigDecimal avg7;
    private BigDecimal avg30;
    private BigDecimal setMedianChange30;
    private BigDecimal change30;
    private String rarity;
    private BigDecimal printingScarcityWeight;
    private LocalDate setReleaseDate;
    private int observedDays;

    static SignalInputs card() {
        return new SignalInputs();
    }

    private static BigDecimal bd(String v) {
        return v == null ? null : new BigDecimal(v);
    }

    SignalInputs price(String current) {
        this.currentPrice = bd(current);
        return this;
    }

    SignalInputs peak180(String peak) {
        this.peak180 = bd(peak);
        return this;
    }

    SignalInputs peaks(String peak90, String peak180) {
        this.peak90 = bd(peak90);
        this.peak180 = bd(peak180);
        return this;
    }

    /** Our own moving averages — available only after we have accumulated history. */
    SignalInputs movingAverages(String shortMa, String longMa) {
        this.ma7 = bd(shortMa);
        this.ma30 = bd(longMa);
        return this;
    }

    /** Cardmarket's precomputed averages — available on day one. */
    SignalInputs cardmarketAverages(String shortAvg, String longAvg) {
        this.avg7 = bd(shortAvg);
        this.avg30 = bd(longAvg);
        return this;
    }

    SignalInputs slope90(String slope) {
        this.slope90 = bd(slope);
        return this;
    }

    SignalInputs change(String cardChange, String setMedianChange) {
        this.change30 = bd(cardChange);
        this.setMedianChange30 = bd(setMedianChange);
        return this;
    }

    SignalInputs spread(String spreadRatio) {
        this.spreadRatio = bd(spreadRatio);
        return this;
    }

    SignalInputs volatility(String volatility) {
        this.volatility = bd(volatility);
        return this;
    }

    SignalInputs releasedMonthsAgo(int months) {
        this.setReleaseDate = LocalDate.now().minusMonths(months);
        return this;
    }

    SignalInputs rarity(String rarity) {
        this.rarity = rarity;
        return this;
    }

    SignalInputs printingWeight(String weight) {
        this.printingScarcityWeight = bd(weight);
        return this;
    }

    SignalInputs observedDays(int days) {
        this.observedDays = days;
        return this;
    }

    CardSignalInput build() {
        return new CardSignalInput("base1-4", "holofoil", "tcgplayer",
                currentPrice, peak90, peak180, ma7, ma30, ma90,
                slope30, slope90, volatility, spreadRatio,
                avg7, avg30, setMedianChange30, change30,
                rarity, printingScarcityWeight, setReleaseDate, observedDays);
    }
}
