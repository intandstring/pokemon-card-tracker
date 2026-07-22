package com.pokedex.catalog;

import java.io.Serializable;
import java.util.Objects;

/** Composite key for {@link CardPrice}: one row per card, printing and source. */
public class CardPriceId implements Serializable {

    private String card;
    private String printingCode;
    private String sourceCode;

    protected CardPriceId() {
    }

    public CardPriceId(String card, String printingCode, String sourceCode) {
        this.card = card;
        this.printingCode = printingCode;
        this.sourceCode = sourceCode;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CardPriceId other)) {
            return false;
        }
        return Objects.equals(card, other.card)
                && Objects.equals(printingCode, other.printingCode)
                && Objects.equals(sourceCode, other.sourceCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(card, printingCode, sourceCode);
    }
}
