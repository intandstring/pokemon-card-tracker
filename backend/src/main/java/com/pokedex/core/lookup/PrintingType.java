package com.pokedex.core.lookup;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * A printing variant, named exactly as pokemontcg.io names it (the keys of
 * {@code tcgplayer.prices}). The vocabulary belongs to the external API, so the
 * sync registers unknown codes instead of rejecting them.
 */
@Entity
@Table(name = "printing_type")
public class PrintingType {

    @Id
    private String code;

    @Column(nullable = false)
    private String label;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 100;

    @Column(name = "scarcity_weight", nullable = false)
    private BigDecimal scarcityWeight = BigDecimal.ONE;

    protected PrintingType() {
    }

    public PrintingType(String code, String label, int sortOrder, BigDecimal scarcityWeight) {
        this.code = code;
        this.label = label;
        this.sortOrder = sortOrder;
        this.scarcityWeight = scarcityWeight;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public BigDecimal getScarcityWeight() {
        return scarcityWeight;
    }
}
