package com.pokedex.signals;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.pokedex.signals.SignalInputs.card;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * How the components combine, and how honest the result is about itself.
 *
 * <p>The composite is easy to get wrong in a way nobody notices: score missing data as
 * zero and a brand-new card looks terrible; score it as 50 and it looks averagely
 * promising. Both are lies. The rule under test is that unknown components are excluded
 * from the average and reduce <em>confidence</em> instead.
 */
class SignalScorerTest {

    /** A component that always returns the same score, for exercising the weighting. */
    private record Fixed(String code, Double score) implements SignalComponent {
        @Override
        public ComponentScore score(CardSignalInput input) {
            return score == null
                    ? ComponentScore.notComputable()
                    : ComponentScore.of(score, "fixed");
        }
    }

    private static Map<String, BigDecimal> weights(Object... pairs) {
        var map = new java.util.LinkedHashMap<String, BigDecimal>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], BigDecimal.valueOf((Double) pairs[i + 1]));
        }
        return map;
    }

    @Test
    void compositeIsTheWeightedAverageOfComputableComponents() {
        var scorer = new SignalScorer(List.of(new Fixed("a", 100.0), new Fixed("b", 0.0)));

        var result = scorer.score(card().observedDays(120).build(), weights("a", 0.75, "b", 0.25));

        // 100*0.75 + 0*0.25 = 75
        assertThat(result.composite()).isEqualByComparingTo("75.00");
    }

    @Test
    void unknownComponentsAreExcludedRatherThanCountedAsZero() {
        var scorer = new SignalScorer(List.of(new Fixed("a", 80.0), new Fixed("b", null)));

        var result = scorer.score(card().observedDays(120).build(), weights("a", 0.5, "b", 0.5));

        // 80, not 40. Counting the unknown half as zero would halve the score of every
        // card the app simply hasn't watched long enough.
        assertThat(result.composite()).isEqualByComparingTo("80.00");
        assertThat(result.computedWeight()).isEqualTo(0.5);
    }

    @Test
    void missingWeightShowsUpAsLowerConfidenceNotALowerScore() {
        var scorer = new SignalScorer(List.of(new Fixed("a", 80.0), new Fixed("b", null)));

        var full = scorer.score(card().observedDays(120).build(), weights("a", 1.0));
        var partial = scorer.score(card().observedDays(120).build(), weights("a", 0.5, "b", 0.5));

        assertThat(partial.composite()).isEqualByComparingTo(full.composite());
        assertThat(partial.confidence()).isLessThan(full.confidence());
    }

    @Test
    void nothingComputableMeansNoScoreAtAll() {
        var scorer = new SignalScorer(List.of(new Fixed("a", null)));

        var result = scorer.score(card().build(), weights("a", 1.0));

        // Null, not zero: a card we know nothing about must not be rankable at the
        // bottom of the board as though we had assessed it.
        assertThat(result.composite()).isNull();
        assertThat(result.confidence()).isEqualTo(Confidence.NONE);
    }

    @Test
    void zeroWeightedComponentsAreSkippedEntirely() {
        var scorer = new SignalScorer(List.of(new Fixed("a", 90.0), new Fixed("b", 10.0)));

        var result = scorer.score(card().observedDays(120).build(), weights("a", 1.0, "b", 0.0));

        assertThat(result.composite()).isEqualByComparingTo("90.00");
        assertThat(result.breakdown()).containsOnlyKeys("a");
    }

    @Test
    void confidenceRisesWithObservedHistory() {
        var scorer = new SignalScorer(List.of(new Fixed("a", 70.0)));
        var w = weights("a", 1.0);

        assertThat(scorer.score(card().observedDays(1).build(), w).confidence())
                .isEqualTo(Confidence.LOW);
        assertThat(scorer.score(card().observedDays(20).build(), w).confidence())
                .isEqualTo(Confidence.LOW);
        assertThat(scorer.score(card().observedDays(45).build(), w).confidence())
                .isEqualTo(Confidence.MODERATE);
        assertThat(scorer.score(card().observedDays(200).build(), w).confidence())
                .isEqualTo(Confidence.GOOD);
    }

    @Test
    void aThinlyEvidencedScoreIsNeverMarkedGoodHoweverLongWeHaveWatched() {
        var scorer = new SignalScorer(List.of(
                new Fixed("a", 95.0), new Fixed("b", null), new Fixed("c", null)));

        var result = scorer.score(card().observedDays(500).build(),
                weights("a", 0.2, "b", 0.4, "c", 0.4));

        // Years of history behind one fifth of the weight is still a partial picture.
        assertThat(result.composite()).isEqualByComparingTo("95.00");
        assertThat(result.confidence()).isEqualTo(Confidence.VERY_LOW);
    }

    @Test
    void theBreakdownKeepsEveryWeightedComponentIncludingTheUnknownOnes() {
        var scorer = new SignalScorer(List.of(new Fixed("a", 60.0), new Fixed("b", null)));

        var result = scorer.score(card().observedDays(10).build(), weights("a", 0.5, "b", 0.5));

        // The UI shows its working, which includes saying which parts it couldn't do.
        assertThat(result.breakdown()).containsOnlyKeys("a", "b");
        assertThat(result.breakdown().get("b").isComputable()).isFalse();
    }
}
