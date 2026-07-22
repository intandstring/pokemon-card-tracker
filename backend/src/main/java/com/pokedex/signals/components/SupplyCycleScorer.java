package com.pokedex.signals.components;

import com.pokedex.signals.CardSignalInput;
import com.pokedex.signals.ComponentScore;
import com.pokedex.signals.SignalComponent;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Where the set sits in its print-run life.
 *
 * <p>The one component that uses no price data at all, which is deliberate: it is the
 * only structural claim the engine makes, and it works from day one. While a set is in
 * print, supply expands to meet demand. Once printing stops, sealed product gets opened,
 * graded, and lost, and supply only tightens from there.
 *
 * <p>The 12–30 month window is a heuristic about that transition, not a measurement.
 * It is weighted modestly for exactly that reason.
 */
@Component
public class SupplyCycleScorer implements SignalComponent {

    private static final int RAMP_START_MONTHS = 6;
    private static final int SWEET_SPOT_START_MONTHS = 12;
    private static final int SWEET_SPOT_END_MONTHS = 30;
    /** Past this the set is simply old; age alone stops being informative. */
    private static final int DECAY_END_MONTHS = 96;

    @Override
    public String code() {
        return "supply_cycle";
    }

    @Override
    public ComponentScore score(CardSignalInput input) {
        LocalDate released = input.setReleaseDate();
        if (released == null) {
            return ComponentScore.notComputable("Set release date unknown");
        }

        long months = ChronoUnit.MONTHS.between(released, LocalDate.now());
        if (months < 0) {
            return ComponentScore.of(0, "Not released yet");
        }

        if (months < RAMP_START_MONTHS) {
            return ComponentScore.of(10, "Still in print — supply is still expanding");
        }
        if (months < SWEET_SPOT_START_MONTHS) {
            double t = (months - RAMP_START_MONTHS) / (double) (SWEET_SPOT_START_MONTHS - RAMP_START_MONTHS);
            return ComponentScore.of(10 + t * 90, "Printing winding down (" + months + " months old)");
        }
        if (months <= SWEET_SPOT_END_MONTHS) {
            return ComponentScore.of(100,
                    months + " months past release — out of print, supply tightening");
        }

        // Older than the window: decay toward a neutral floor rather than to zero. A
        // 20-year-old card is not a bad bet, it is just not a supply-cycle bet.
        double t = Math.min(1, (months - SWEET_SPOT_END_MONTHS)
                / (double) (DECAY_END_MONTHS - SWEET_SPOT_END_MONTHS));
        return ComponentScore.of(100 - t * 60,
                months + " months past release — supply long since settled");
    }
}
