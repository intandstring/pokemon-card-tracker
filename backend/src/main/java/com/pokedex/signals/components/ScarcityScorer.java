package com.pokedex.signals.components;

import com.pokedex.signals.CardSignalInput;
import com.pokedex.signals.ComponentScore;
import com.pokedex.signals.SignalComponent;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * A mild tilt toward cards that were scarce when printed.
 *
 * <p>Rarity strings are free text from an external API and there are dozens of them, so
 * this matches on substrings rather than an exhaustive list — new rarity names appear
 * with every set, and an unrecognised one should land mid-scale rather than break the
 * component.
 *
 * <p>Weighted lightly on purpose. Scarcity is already priced in: everyone can see a card
 * is a secret rare. It breaks ties between otherwise similar candidates; it is not a
 * reason to buy on its own.
 */
@Component
public class ScarcityScorer implements SignalComponent {

    @Override
    public String code() {
        return "scarcity";
    }

    @Override
    public ComponentScore score(CardSignalInput input) {
        String rarity = input.rarity();
        if (rarity == null || rarity.isBlank()) {
            return ComponentScore.notComputable("Rarity unknown");
        }

        String r = rarity.toLowerCase(Locale.ROOT);
        int base;
        if (r.contains("secret") || r.contains("hyper") || r.contains("rainbow")) {
            base = 95;
        } else if (r.contains("illustration") || r.contains("special") || r.contains("gold")) {
            base = 88;
        } else if (r.contains("ultra") || r.contains("full art")) {
            base = 78;
        } else if (r.contains("holo")) {
            base = 62;
        } else if (r.contains("rare")) {
            base = 50;
        } else if (r.contains("uncommon")) {
            base = 25;
        } else if (r.contains("common")) {
            base = 12;
        } else {
            // Promos and the long tail of one-off rarity names.
            base = 45;
        }

        // The printing variant carries its own scarcity (1st edition, holo treatments),
        // as a multiplier defined in the printing_type lookup.
        BigDecimal weight = input.printingScarcityWeight();
        double multiplier = weight == null ? 1.0 : weight.doubleValue();
        double score = base * multiplier;

        return ComponentScore.of(score, rarity);
    }
}
