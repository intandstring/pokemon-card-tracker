package com.pokedex.core.lookup;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A marketplace we read prices from. Codes the application branches on are named
 * constants here; any other row is free to come and go.
 */
@Entity
@Table(name = "price_source")
public class PriceSource {

    /** USD, priced per printing variant. The valuation source for the collection. */
    public static final String TCGPLAYER = "tcgplayer";

    /** EUR, one price block per card, but carries the avg1/avg7/avg30 rolling averages. */
    public static final String CARDMARKET = "cardmarket";

    @Id
    private String code;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private String currency;

    @Column(name = "per_printing", nullable = false)
    private boolean perPrinting = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 100;

    protected PriceSource() {
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getCurrency() {
        return currency;
    }

    public boolean isPerPrinting() {
        return perPrinting;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
