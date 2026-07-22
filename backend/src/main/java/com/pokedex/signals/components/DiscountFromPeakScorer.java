package com.pokedex.signals.components;

import com.pokedex.signals.CardSignalInput;
import com.pokedex.signals.ComponentScore;
import com.pokedex.signals.SignalComponent;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * How far below its own recent high the card is trading.
 *
 * <p>Scores the discount, not the fall: a card 40% off its peak is interesting, but the
 * score deliberately tops out well before a total collapse. A card down 90% is usually
 * broken rather than cheap, so the curve turns back down past ~60% — otherwise the board
 * would rank the worst cards in the catalogue highest, which is exactly backwards.
 */
@Component
public class DiscountFromPeakScorer implements SignalComponent {

    /** The discount that scores highest. Past this, something is probably wrong. */
    private static final double IDEAL_DISCOUNT = 0.40;
    /** Beyond this the score is floored — a collapse, not a dip. */
    private static final double COLLAPSE_DISCOUNT = 0.85;

    @Override
    public String code() {
        return "discount_from_peak";
    }

    @Override
    public ComponentScore score(CardSignalInput input) {
        BigDecimal current = input.currentPrice();
        // Prefer the longer window when we have it: a 90-day peak on a card that has
        // been sliding for a year understates how far it has actually come down.
        BigDecimal peak = input.peak180() != null ? input.peak180() : input.peak90();

        if (current == null || peak == null || peak.signum() <= 0) {
            return ComponentScore.notComputable("No peak observed yet");
        }

        double discount = 1.0 - current.divide(peak, 6, RoundingMode.HALF_UP).doubleValue();

        if (discount <= 0) {
            return ComponentScore.of(0, "At or above its recent high — nothing on sale here");
        }

        double score;
        if (discount <= IDEAL_DISCOUNT) {
            // 0 → 40% discount maps onto 0 → 100.
            score = 100 * (discount / IDEAL_DISCOUNT);
        } else if (discount >= COLLAPSE_DISCOUNT) {
            score = 15;
        } else {
            // 40% → 85% decays 100 → 15. Still cheap, but increasingly likely to be
            // cheap for a reason.
            double t = (discount - IDEAL_DISCOUNT) / (COLLAPSE_DISCOUNT - IDEAL_DISCOUNT);
            score = 100 - t * 85;
        }

        String pct = BigDecimal.valueOf(discount * 100).setScale(0, RoundingMode.HALF_UP).toPlainString();
        String note = discount >= COLLAPSE_DISCOUNT
                ? pct + "% below its high — steep enough to suspect a reason"
                : pct + "% below its recent high";
        return ComponentScore.of(score, note);
    }
}
