package com.pokedex.signals;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A component's verdict: 0–100 where higher means "more interesting", plus a
 * plain-English reason.
 *
 * <p>Every component scores in the same direction, including the ones that describe a
 * risk — {@code liquidity} scores <em>high</em> for a tight market rather than scoring
 * high for danger and being subtracted. Uniform direction means the composite is an
 * ordinary weighted average with no sign-flips to get wrong, and it means the UI can
 * render every bar the same way.
 *
 * <p>A null {@code value} means the component could not be computed. It is left out of
 * the weighted average entirely rather than counted as zero, because "we don't know"
 * and "this is bad" are different claims.
 */
public record ComponentScore(BigDecimal value, String explanation) {

    private static final ComponentScore NOT_COMPUTABLE =
            new ComponentScore(null, "Not enough history yet");

    public static ComponentScore notComputable() {
        return NOT_COMPUTABLE;
    }

    public static ComponentScore notComputable(String why) {
        return new ComponentScore(null, why);
    }

    /** Clamps to 0–100 so no component can dominate by overshooting its range. */
    public static ComponentScore of(double raw, String explanation) {
        double clamped = Math.max(0, Math.min(100, raw));
        return new ComponentScore(
                BigDecimal.valueOf(clamped).setScale(2, RoundingMode.HALF_UP), explanation);
    }

    public boolean isComputable() {
        return value != null;
    }
}
