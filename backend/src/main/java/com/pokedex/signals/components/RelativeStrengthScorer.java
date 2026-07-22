package com.pokedex.signals.components;

import com.pokedex.signals.CardSignalInput;
import com.pokedex.signals.ComponentScore;
import com.pokedex.signals.SignalComponent;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Is the card falling on its own, or with its whole set?
 *
 * <p>The distinction is the point. A card sliding while its set holds up has a
 * card-specific problem — a reprint, a rotation, a format ban — and cheapness there is
 * usually permanent. A card sliding because its entire set is out of favour is riding a
 * cycle, and cycles turn.
 *
 * <p>So this scores <em>underperformance against the set</em> as interesting only when
 * the set itself is soft; a card underperforming a rising set scores badly.
 */
@Component
public class RelativeStrengthScorer implements SignalComponent {

    /** A 15-point gap against the set is treated as a decisive divergence. */
    private static final double FULL_DIVERGENCE = 0.15;

    @Override
    public String code() {
        return "relative_strength";
    }

    @Override
    public ComponentScore score(CardSignalInput input) {
        BigDecimal cardChange = input.change30();
        BigDecimal setChange = input.setMedianChange30();

        if (cardChange == null || setChange == null) {
            return ComponentScore.notComputable("Not enough history to compare with the set");
        }

        double card = cardChange.doubleValue();
        double set = setChange.doubleValue();
        double divergence = card - set;

        double score;
        String note;

        if (set < 0) {
            // The whole set is down. A card falling roughly in line with it is the
            // interesting case — depressed by the cycle rather than by its own problem.
            double alignment = 1 - Math.min(1, Math.abs(divergence) / FULL_DIVERGENCE);
            score = 50 + 50 * alignment;
            note = "Set is down %s%%; this card %s%% — moving with its set"
                    .formatted(pct(set), pct(card));
            if (divergence < -FULL_DIVERGENCE) {
                // Falling much harder than its own set: that is card-specific.
                score = 20;
                note = "Falling faster than its set (%s%% vs %s%%) — looks card-specific"
                        .formatted(pct(card), pct(set));
            }
        } else {
            // The set is flat or rising. A card going the other way is a warning, not
            // a discount.
            score = divergence >= 0
                    ? 55
                    : Math.max(0, 50 + 50 * (divergence / FULL_DIVERGENCE));
            note = divergence >= 0
                    ? "Keeping pace with a steady set"
                    : "Falling while its set holds up (%s%% vs %s%%) — a card-specific problem"
                            .formatted(pct(card), pct(set));
        }

        return ComponentScore.of(score, note);
    }

    private static String pct(double fraction) {
        return BigDecimal.valueOf(fraction * 100).setScale(1, RoundingMode.HALF_UP).toPlainString();
    }
}
