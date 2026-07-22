package com.pokedex.collection;

import com.pokedex.catalog.Card;
import com.pokedex.core.lookup.CardCondition;
import com.pokedex.core.lookup.PrintingType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One acquisition of one card — a "lot", not a running total.
 *
 * <p>Buying the same card twice at different prices makes two rows. Collapsing them
 * into a single quantity would average away the purchase history that cost basis, and
 * therefore every gain/loss figure, depends on.
 */
@Entity
@Table(name = "holding")
public class Holding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_id", nullable = false)
    private Card card;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "printing_code", nullable = false)
    private PrintingType printing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "condition_code", nullable = false)
    private CardCondition condition;

    @Column(nullable = false)
    private int quantity;

    /**
     * Per-copy price paid, USD. Null is meaningful and common: a card pulled from a
     * pack or taken in trade has no purchase price, and recording 0 would report the
     * whole of its value as profit.
     */
    @Column(name = "acquired_price")
    private BigDecimal acquiredPrice;

    @Column(name = "acquired_date")
    private LocalDate acquiredDate;

    private String notes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected Holding() {
    }

    public Holding(Card card, PrintingType printing, CardCondition condition, int quantity) {
        this.card = card;
        this.printing = printing;
        this.condition = condition;
        this.quantity = quantity;
    }

    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }

    /** Total paid for this lot, or null when no purchase price was recorded. */
    public BigDecimal costBasis() {
        return acquiredPrice == null ? null : acquiredPrice.multiply(BigDecimal.valueOf(quantity));
    }

    public Long getId() {
        return id;
    }

    public Card getCard() {
        return card;
    }

    public PrintingType getPrinting() {
        return printing;
    }

    public void setPrinting(PrintingType printing) {
        this.printing = printing;
    }

    public CardCondition getCondition() {
        return condition;
    }

    public void setCondition(CardCondition condition) {
        this.condition = condition;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getAcquiredPrice() {
        return acquiredPrice;
    }

    public void setAcquiredPrice(BigDecimal acquiredPrice) {
        this.acquiredPrice = acquiredPrice;
    }

    public LocalDate getAcquiredDate() {
        return acquiredDate;
    }

    public void setAcquiredDate(LocalDate acquiredDate) {
        this.acquiredDate = acquiredDate;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
