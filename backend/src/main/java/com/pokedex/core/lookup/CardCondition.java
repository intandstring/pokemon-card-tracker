package com.pokedex.core.lookup;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * A grading tier and what it does to a card's value.
 *
 * <p>The multiplier is the whole point: upstream market prices describe Near Mint
 * copies, so a played copy is the same catalog row but not the same money. Values are
 * data, changed by migration rather than by editing code.
 */
@Entity
@Table(name = "card_condition")
public class CardCondition {

    /** The grade assumed when the collector doesn't say otherwise. */
    public static final String NEAR_MINT = "NEAR_MINT";

    @Id
    private String code;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private String abbreviation;

    @Column(name = "value_multiplier", nullable = false)
    private BigDecimal valueMultiplier;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault;

    protected CardCondition() {
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getAbbreviation() {
        return abbreviation;
    }

    public BigDecimal getValueMultiplier() {
        return valueMultiplier;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isDefault() {
        return isDefault;
    }
}
