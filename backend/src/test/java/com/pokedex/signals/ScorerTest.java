package com.pokedex.signals;

import com.pokedex.signals.components.DiscountFromPeakScorer;
import com.pokedex.signals.components.LiquidityScorer;
import com.pokedex.signals.components.MomentumScorer;
import com.pokedex.signals.components.RelativeStrengthScorer;
import com.pokedex.signals.components.ScarcityScorer;
import com.pokedex.signals.components.SupplyCycleScorer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.pokedex.signals.SignalInputs.card;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The scorers, against synthetic inputs with known shapes.
 *
 * <p>Plain unit tests: no database, no network. That is the point. The scoring judgement
 * is the part of this app most likely to be quietly wrong, and real market data cannot
 * check it for months — but a steady decline, a V-shaped reversal and a flat noisy line
 * have known correct answers today.
 */
class ScorerTest {

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Nested
    class DiscountFromPeak {

        private final DiscountFromPeakScorer scorer = new DiscountFromPeakScorer();

        @Test
        void noPeakMeansNotComputable() {
            assertThat(scorer.score(card().price("100").build()).isComputable()).isFalse();
        }

        @Test
        void atItsHighScoresZero() {
            var in = card().price("100").peak180("100").build();
            assertThat(scorer.score(in).value()).isEqualByComparingTo("0");
        }

        @Test
        void fortyPercentOffItsPeakScoresHighest() {
            var in = card().price("60").peak180("100").build();
            assertThat(scorer.score(in).value()).isEqualByComparingTo("100.00");
        }

        @Test
        void aModestDipScoresProportionally() {
            // 20% off — half of the ideal 40% discount.
            var in = card().price("80").peak180("100").build();
            assertThat(scorer.score(in).value()).isEqualByComparingTo("50.00");
        }

        @Test
        void aCollapseScoresLowerThanAHealthyDiscount() {
            // The trap this guards: ranking purely by "cheapest against its own peak"
            // puts every dead card at the top of the board. Down 92% is broken, not cheap.
            var collapsed = scorer.score(card().price("8").peak180("100").build()).value();
            var healthy = scorer.score(card().price("60").peak180("100").build()).value();

            assertThat(collapsed).isLessThan(healthy);
            assertThat(collapsed).isLessThanOrEqualTo(bd("20"));
        }

        @Test
        void prefersTheLongerWindowWhenBothExist() {
            // A card sliding all year: its 90-day peak understates how far it has come down.
            var in = card().price("60").peaks("80", "120").build();
            assertThat(scorer.score(in).explanation()).contains("50%");
        }
    }

    @Nested
    class Momentum {

        private final MomentumScorer scorer = new MomentumScorer();

        @Test
        void noAveragesMeansNotComputable() {
            assertThat(scorer.score(card().build()).isComputable()).isFalse();
        }

        @Test
        void aFlatSeriesScoresNeutralRatherThanBadly() {
            var in = card().movingAverages("100", "100").build();
            assertThat(scorer.score(in).value()).isEqualByComparingTo("50.00");
        }

        @Test
        void shortAverageAboveLongScoresAboveNeutral() {
            var in = card().movingAverages("105", "100").build();
            assertThat(scorer.score(in).value()).isEqualByComparingTo("75.00");
        }

        @Test
        void aSteadyDeclineScoresBelowNeutral() {
            var in = card().movingAverages("92", "100").build();
            assertThat(scorer.score(in).value()).isLessThan(bd("50"));
        }

        @Test
        void aReversalOutOfADowntrendBeatsTheSameRiseWithoutOne() {
            // The V-shape the engine exists to find: still falling across 90 days, but the
            // short average has crossed above the long one.
            var reversal = card().movingAverages("105", "100").slope90("-0.002").build();
            var plainRise = card().movingAverages("105", "100").build();

            assertThat(scorer.score(reversal).value())
                    .isGreaterThan(scorer.score(plainRise).value());
        }

        @Test
        void fallsBackToCardmarketAveragesWithNoHistoryOfOurOwn() {
            // Day one. Without this fallback the board is empty for a quarter.
            var score = scorer.score(card().cardmarketAverages("110", "100").build());

            assertThat(score.isComputable()).isTrue();
            assertThat(score.explanation()).contains("Cardmarket");
        }

        @Test
        void implausibleCardmarketAveragesAreDistrustedRatherThanBelieved() {
            // Observed in the real catalogue: a 31-cent Buizel reporting a 7-day average
            // five times its 30-day. On thin cards one odd sale swings the mean, and this
            // component is a quarter of the score — believing it sailed junk to the top
            // of the board.
            var score = scorer.score(card().cardmarketAverages("259", "49").build());

            assertThat(score.isComputable()).isFalse();
            assertThat(score.explanation()).contains("disagree");
        }

        @Test
        void aBelievableCardmarketMoveIsStillUsed() {
            // The guard must not swallow ordinary movement — only the implausible tail.
            var score = scorer.score(card().cardmarketAverages("115", "100").build());

            assertThat(score.isComputable()).isTrue();
            assertThat(score.value()).isGreaterThan(bd("50"));
        }

        @Test
        void ourOwnAveragesAreTrustedEvenWhenTheMoveIsLarge() {
            // These are measurements we took ourselves, not somebody else's summary of a
            // market we cannot see, so a big move is a finding rather than a suspicion.
            var score = scorer.score(card().movingAverages("300", "100").build());

            assertThat(score.isComputable()).isTrue();
            assertThat(score.value()).isEqualByComparingTo("100.00");
        }

        @Test
        void prefersOurOwnAveragesOverCardmarketWhenBothExist() {
            var score = scorer.score(card()
                    .movingAverages("105", "100")
                    .cardmarketAverages("50", "100")
                    .build());

            assertThat(score.explanation()).doesNotContain("Cardmarket");
            assertThat(score.value()).isEqualByComparingTo("75.00");
        }
    }

    @Nested
    class RelativeStrength {

        private final RelativeStrengthScorer scorer = new RelativeStrengthScorer();

        @Test
        void withoutASetComparisonItIsNotComputable() {
            assertThat(scorer.score(card().change("-0.10", null).build()).isComputable()).isFalse();
        }

        @Test
        void fallingWithADepressedSetIsInteresting() {
            // The whole set is soft — a cycle, not a problem with this card.
            var in = card().change("-0.20", "-0.18").build();
            assertThat(scorer.score(in).value()).isGreaterThan(bd("80"));
        }

        @Test
        void fallingWhileTheSetHoldsUpIsAWarning() {
            var score = scorer.score(card().change("-0.20", "0.02").build());

            assertThat(score.value()).isLessThan(bd("30"));
            assertThat(score.explanation()).contains("card-specific");
        }

        @Test
        void fallingFarHarderThanItsOwnSetIsAlsoAWarning() {
            // Set down 5%, card down 45%: that gap is about this card, not the cycle.
            var in = card().change("-0.45", "-0.05").build();
            assertThat(scorer.score(in).value()).isLessThanOrEqualTo(bd("20"));
        }
    }

    @Nested
    class SupplyCycle {

        private final SupplyCycleScorer scorer = new SupplyCycleScorer();

        @Test
        void unknownReleaseDateIsNotComputable() {
            assertThat(scorer.score(card().build()).isComputable()).isFalse();
        }

        @Test
        void aSetStillInPrintScoresLow() {
            assertThat(scorer.score(card().releasedMonthsAgo(2).build()).value())
                    .isLessThan(bd("20"));
        }

        @Test
        void theOutOfPrintWindowScoresHighest() {
            assertThat(scorer.score(card().releasedMonthsAgo(18).build()).value())
                    .isEqualByComparingTo("100.00");
        }

        @Test
        void aVeryOldSetDecaysTowardNeutralRatherThanZero() {
            // A 1999 card is not a bad bet; it is just not a supply-cycle bet.
            var score = scorer.score(card().releasedMonthsAgo(240).build()).value();

            assertThat(score).isLessThan(bd("60"));
            assertThat(score).isGreaterThanOrEqualTo(bd("40"));
        }
    }

    @Nested
    class Liquidity {

        private final LiquidityScorer scorer = new LiquidityScorer();

        @Test
        void withNeitherSpreadNorVolatilityItIsNotComputable() {
            assertThat(scorer.score(card().build()).isComputable()).isFalse();
        }

        @Test
        void aTightSpreadScoresHigh() {
            assertThat(scorer.score(card().spread("0.15").build()).value())
                    .isEqualByComparingTo("100.00");
        }

        @Test
        void aWideSpreadIsPushedToTheFloor() {
            // $10 low against $400 high is not a price, it is a rumour — and every other
            // component computed from it inherits the noise.
            var score = scorer.score(card().spread("3.0").build());

            assertThat(score.value()).isLessThanOrEqualTo(bd("10"));
            assertThat(score.explanation()).contains("thin market");
        }

        @Test
        void volatilityCanOnlyMakeItWorseNeverBetter() {
            var steady = scorer.score(card().spread("0.15").volatility("0.02").build()).value();
            var wild = scorer.score(card().spread("0.15").volatility("0.60").build()).value();

            assertThat(wild).isLessThan(steady);
            assertThat(steady).isEqualByComparingTo("100.00");
        }
    }

    @Nested
    class Scarcity {

        private final ScarcityScorer scorer = new ScarcityScorer();

        @Test
        void unknownRarityIsNotComputable() {
            assertThat(scorer.score(card().build()).isComputable()).isFalse();
        }

        @Test
        void rarerPrintsScoreHigher() {
            var common = scorer.score(card().rarity("Common").build()).value();
            var rare = scorer.score(card().rarity("Rare Holo").build()).value();
            var secret = scorer.score(card().rarity("Rare Secret").build()).value();

            assertThat(common).isLessThan(rare);
            assertThat(rare).isLessThan(secret);
        }

        @Test
        void anUnrecognisedRarityLandsMidScaleRatherThanBreaking() {
            // New rarity names arrive with every set; the component must absorb them.
            assertThat(scorer.score(card().rarity("Ultra Shiny Terastal Whatever").build())
                    .isComputable()).isTrue();
        }

        @Test
        void thePrintingVariantMultiplierApplies() {
            var unlimited = scorer.score(card().rarity("Rare Holo").printingWeight("1.00").build()).value();
            var firstEdition = scorer.score(card().rarity("Rare Holo").printingWeight("1.75").build()).value();

            assertThat(firstEdition).isGreaterThan(unlimited);
        }
    }
}
