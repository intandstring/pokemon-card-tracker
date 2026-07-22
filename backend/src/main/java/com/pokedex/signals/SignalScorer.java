package com.pokedex.signals;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Assembles the registered components into one score.
 *
 * <p>Components are injected as a list, so adding a dimension is one class plus one
 * {@code signal_weight} row — this class never changes.
 */
@Service
public class SignalScorer {

    private final List<SignalComponent> components;

    public SignalScorer(List<SignalComponent> components) {
        this.components = components;
    }

    /** The full result: the number, its confidence, and every component's working. */
    public record Result(BigDecimal composite,
                         Confidence confidence,
                         Map<String, ComponentScore> breakdown,
                         double computedWeight) {
    }

    /**
     * Scores one card against the supplied weights.
     *
     * <p>The composite is a weighted average over the components that could actually be
     * computed, renormalised by the weight that participated. A card missing half its
     * components is therefore not penalised into the floor — it is scored on what is
     * known and marked down in <em>confidence</em> instead. Conflating the two would
     * make "we don't know yet" indistinguishable from "we looked and it's bad".
     */
    public Result score(CardSignalInput input, Map<String, BigDecimal> weights) {
        Map<String, ComponentScore> breakdown = new LinkedHashMap<>();
        double weightedSum = 0;
        double computedWeight = 0;
        double totalWeight = 0;

        for (SignalComponent component : components) {
            BigDecimal weight = weights.get(component.code());
            if (weight == null || weight.signum() <= 0) {
                // Disabled or unweighted: skip entirely rather than scoring it at zero
                // weight, so it doesn't clutter the breakdown the user reads.
                continue;
            }
            totalWeight += weight.doubleValue();

            ComponentScore score = component.score(input);
            breakdown.put(component.code(), score);
            if (score.isComputable()) {
                weightedSum += score.value().doubleValue() * weight.doubleValue();
                computedWeight += weight.doubleValue();
            }
        }

        double share = totalWeight <= 0 ? 0 : computedWeight / totalWeight;
        Confidence confidence = Confidence.of(input.observedDays(), share);

        BigDecimal composite = computedWeight <= 0
                ? null
                : BigDecimal.valueOf(weightedSum / computedWeight).setScale(2, RoundingMode.HALF_UP);

        return new Result(composite, confidence, breakdown, share);
    }
}
