package com.pokedex.signals;

/**
 * How much the score is actually backed by.
 *
 * <p>Shown next to every card on the board, because a composite of 82 computed from one
 * day of Cardmarket averages and a composite of 82 computed from six months of our own
 * history look identical and mean completely different things. Without this the board
 * would be at its most confident-looking exactly when it knows least.
 */
public enum Confidence {
    /** Nothing computable at all. */
    NONE,
    /** Structural components only (supply cycle, scarcity) — no real price history. */
    VERY_LOW,
    /** Under a month of history, or most of the weight missing. */
    LOW,
    /** A month or more; trends start to be readable. */
    MODERATE,
    /** A full quarter or more of history behind most of the weight. */
    GOOD;

    /**
     * @param observedDays   distinct days of our own price history
     * @param computedWeight share of total weight that produced a score (0–1)
     */
    public static Confidence of(int observedDays, double computedWeight) {
        if (computedWeight <= 0) {
            return NONE;
        }
        // Missing weight caps confidence regardless of history: a score assembled from
        // a third of the components is a partial picture however long we have watched.
        if (computedWeight < 0.35) {
            return VERY_LOW;
        }
        if (observedDays < 7) {
            // Day one. Only the structural and Cardmarket-derived components can fire.
            return computedWeight >= 0.6 ? LOW : VERY_LOW;
        }
        if (observedDays < 30) {
            return LOW;
        }
        if (observedDays < 90) {
            return computedWeight >= 0.7 ? MODERATE : LOW;
        }
        return computedWeight >= 0.7 ? GOOD : MODERATE;
    }
}
