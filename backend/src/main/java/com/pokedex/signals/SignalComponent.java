package com.pokedex.signals;

/**
 * One scored dimension of the opportunity score.
 *
 * <p>Adding a dimension is one class plus one row in {@code signal_weight} — nothing
 * else changes, because the composite is assembled by iterating the registered
 * components rather than by a hardcoded formula.
 */
public interface SignalComponent {

    /** Matches {@code signal_weight.code}. */
    String code();

    /**
     * Scores the card, or returns {@link ComponentScore#notComputable} when the inputs
     * it needs are missing.
     *
     * <p>Returning "not computable" rather than a neutral 50 is the whole contract: a
     * component that quietly scores mid-range on absent data would let a card with no
     * history at all look averagely promising, which is precisely the false confidence
     * this engine is built to avoid.
     */
    ComponentScore score(CardSignalInput input);
}
