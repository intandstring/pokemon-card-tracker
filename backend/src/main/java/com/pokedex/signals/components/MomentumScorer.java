package com.pokedex.signals.components;

import com.pokedex.signals.CardSignalInput;
import com.pokedex.signals.ComponentScore;
import com.pokedex.signals.SignalComponent;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Has the decline turned?
 *
 * <p>Two sources, in order of preference. Our own moving averages and trend slope are
 * better, but need months of history. Cardmarket ships {@code avg7}/{@code avg30}
 * already computed, so a fresh install still has something real to say — this is the
 * only component that works on day one, and the reason the board is not simply empty
 * for a quarter.
 *
 * <p>What it hunts is the inflection: a short-term average crossing above a long-term
 * one. Rewarding raw upward momentum instead would just rank whatever already rallied,
 * which is the opposite of finding something before it moves.
 */
@Component
public class MomentumScorer implements SignalComponent {

    /** A 10% gap between the averages is treated as a decisive crossover. */
    private static final double FULL_SIGNAL_RATIO = 0.10;

    /**
     * Plausibility band for Cardmarket's own averages, applied only to that fallback.
     *
     * <p>Measured against the real catalogue: a 31-cent Buizel reports a 7-day average
     * five times its 30-day, and a 27-cent Torchic reports a 1-day average of €10. On
     * thin cards a single odd sale swings the mean, and the resulting ratio is noise
     * wearing the costume of a signal — momentum is a quarter of the score, so those
     * cards were sailing to the top of the board on a bad number.
     *
     * <p>The band is set at a doubling in either direction, just outside the catalogue's
     * own 99th percentile (measured at 2.12). Past that we are reading the tail, where
     * corrupted thin-market data outnumbers real moves — and since the score already caps
     * at a 10% divergence, nothing is lost by abstaining: a believable 12% rise scores
     * the same 100 that an unbelievable 131% one would.
     */
    private static final double MIN_TRUSTED_RATIO = 0.50;
    private static final double MAX_TRUSTED_RATIO = 2.00;

    @Override
    public String code() {
        return "momentum";
    }

    @Override
    public ComponentScore score(CardSignalInput input) {
        BigDecimal shortMa = input.ma7() != null ? input.ma7() : input.avg7();
        BigDecimal longMa = input.ma30() != null ? input.ma30() : input.avg30();
        boolean ownHistory = input.ma7() != null && input.ma30() != null;

        if (shortMa == null || longMa == null || longMa.signum() <= 0) {
            return ComponentScore.notComputable("No moving averages available");
        }

        // Our own averages are measurements we took, so they are trusted as-is. The
        // Cardmarket fallback is somebody else's number about a market we cannot see,
        // and on thin cards it is frequently garbage.
        if (!ownHistory) {
            double level = shortMa.divide(longMa, 6, RoundingMode.HALF_UP).doubleValue();
            if (level < MIN_TRUSTED_RATIO || level > MAX_TRUSTED_RATIO) {
                return ComponentScore.notComputable(
                        "Cardmarket's averages disagree too wildly to trust");
            }
        }

        // Positive when the short average sits above the long one: recent prices are
        // running ahead of the established level.
        double ratio = shortMa.subtract(longMa)
                .divide(longMa, 6, RoundingMode.HALF_UP)
                .doubleValue();

        // Map -10%…+10% onto 0…100, so a flat card sits at a neutral 50 rather than
        // being punished for simply not moving.
        double score = 50 + 50 * (ratio / FULL_SIGNAL_RATIO);

        // A card whose longer trend is still falling while the short average turns up is
        // the textbook reversal. Nudge it, but do not let the nudge invent a signal.
        if (input.slope90() != null && input.slope90().signum() < 0 && ratio > 0) {
            score += 10;
        }

        String pct = BigDecimal.valueOf(ratio * 100).setScale(1, RoundingMode.HALF_UP).toPlainString();
        String basis = ownHistory ? "7-day vs 30-day average" : "Cardmarket 7-day vs 30-day average";
        String direction = ratio > 0 ? "above" : ratio < 0 ? "below" : "level with";
        return ComponentScore.of(score, basis + ": " + pct + "% " + direction);
    }
}
