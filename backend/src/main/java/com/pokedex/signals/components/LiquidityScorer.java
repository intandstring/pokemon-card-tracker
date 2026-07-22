package com.pokedex.signals.components;

import com.pokedex.signals.CardSignalInput;
import com.pokedex.signals.ComponentScore;
import com.pokedex.signals.SignalComponent;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * How much the quoted price can be trusted.
 *
 * <p>The data has no sales volume, so the bid/ask spread and the series' own jitter are
 * the only liquidity proxies available. A card quoted $10 low / $400 high does not have
 * a price; it has a rumour, and every other component computed from that number inherits
 * the noise.
 *
 * <p>Scores high for a tight, steady market, so a thin card is dragged down the board
 * rather than promoted by a "discount" that is really just a wide spread. This is the
 * component that stops the engine recommending illiquid junk.
 */
@Component
public class LiquidityScorer implements SignalComponent {

    /** Spread at or below this is a healthy two-sided market. */
    private static final double TIGHT_SPREAD = 0.30;
    /** Beyond this the quote carries almost no information. */
    private static final double WIDE_SPREAD = 2.50;

    /** Day-to-day variation above this reads as noise rather than trend. */
    private static final double HIGH_VOLATILITY = 0.35;

    @Override
    public String code() {
        return "liquidity";
    }

    @Override
    public ComponentScore score(CardSignalInput input) {
        BigDecimal spread = input.spreadRatio();
        BigDecimal volatility = input.volatility();

        if (spread == null && volatility == null) {
            return ComponentScore.notComputable("No spread or volatility data");
        }

        double score = 100;
        String note;

        if (spread != null) {
            double s = spread.doubleValue();
            if (s <= TIGHT_SPREAD) {
                note = "Tight spread — the quoted price is meaningful";
            } else if (s >= WIDE_SPREAD) {
                score = 5;
                note = "Very wide spread (%sx) — thin market, treat the price as a rumour"
                        .formatted(round(s));
                return ComponentScore.of(score, note);
            } else {
                double t = (s - TIGHT_SPREAD) / (WIDE_SPREAD - TIGHT_SPREAD);
                score = 100 - t * 95;
                note = "Spread %sx of mid — %s market".formatted(round(s), t > 0.5 ? "thin" : "moderate");
            }
        } else {
            note = "Spread unknown";
        }

        // Volatility can only make the picture worse, never better: a tight spread on a
        // wildly swinging series is still not a price you can rely on.
        if (volatility != null) {
            double v = volatility.doubleValue();
            if (v >= HIGH_VOLATILITY) {
                score = Math.min(score, 25);
                note = note + "; price swings widely day to day";
            } else if (v > HIGH_VOLATILITY / 2) {
                score = Math.min(score, 60);
            }
        }

        return ComponentScore.of(score, note);
    }

    private static String round(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
