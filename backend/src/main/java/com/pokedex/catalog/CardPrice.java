package com.pokedex.catalog;

import com.pokedex.core.lookup.PriceSource;
import com.pokedex.core.lookup.PrintingType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * The latest observed price for one card, printing and source. Overwritten on every
 * sync — the append-only history lives in {@code price_snapshot} (Phase 3). Keeping
 * "current" separate means portfolio totals are a single indexed join rather than a
 * scan over the full series.
 *
 * <p>The two sources populate different columns: TCGplayer fills low/mid/high/market,
 * Cardmarket fills trend/avg1/avg7/avg30. Neither is complete on its own, and code
 * reading this table must tolerate nulls in the other source's columns.
 */
@Entity
@Table(name = "card_price")
@IdClass(CardPriceId.class)
public class CardPrice {

    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "card_id", nullable = false)
    private Card card;

    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "printing_code", nullable = false)
    private PrintingType printingCode;

    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_code", nullable = false)
    private PriceSource sourceCode;

    private BigDecimal low;
    private BigDecimal mid;
    private BigDecimal high;
    private BigDecimal market;

    @Column(name = "direct_low")
    private BigDecimal directLow;

    private BigDecimal trend;
    private BigDecimal avg1;
    private BigDecimal avg7;
    private BigDecimal avg30;

    @Column(name = "source_updated_on")
    private LocalDate sourceUpdatedOn;

    @Column(name = "observed_at", nullable = false)
    private Instant observedAt = Instant.now();

    protected CardPrice() {
    }

    public CardPrice(Card card, PrintingType printingCode, PriceSource sourceCode) {
        this.card = card;
        this.printingCode = printingCode;
        this.sourceCode = sourceCode;
    }

    /**
     * The number to value a holding at. TCGplayer's {@code market} is the honest
     * choice where present; {@code mid} is the fallback, since {@code low} tracks
     * damaged copies and {@code high} tracks optimists. Cardmarket rows fall back to
     * their trend price.
     */
    public BigDecimal valuationPrice() {
        if (market != null) {
            return market;
        }
        if (mid != null) {
            return mid;
        }
        return trend;
    }

    public Card getCard() {
        return card;
    }

    public PrintingType getPrintingCode() {
        return printingCode;
    }

    public PriceSource getSourceCode() {
        return sourceCode;
    }

    public BigDecimal getLow() {
        return low;
    }

    public void setLow(BigDecimal low) {
        this.low = low;
    }

    public BigDecimal getMid() {
        return mid;
    }

    public void setMid(BigDecimal mid) {
        this.mid = mid;
    }

    public BigDecimal getHigh() {
        return high;
    }

    public void setHigh(BigDecimal high) {
        this.high = high;
    }

    public BigDecimal getMarket() {
        return market;
    }

    public void setMarket(BigDecimal market) {
        this.market = market;
    }

    public BigDecimal getDirectLow() {
        return directLow;
    }

    public void setDirectLow(BigDecimal directLow) {
        this.directLow = directLow;
    }

    public BigDecimal getTrend() {
        return trend;
    }

    public void setTrend(BigDecimal trend) {
        this.trend = trend;
    }

    public BigDecimal getAvg1() {
        return avg1;
    }

    public void setAvg1(BigDecimal avg1) {
        this.avg1 = avg1;
    }

    public BigDecimal getAvg7() {
        return avg7;
    }

    public void setAvg7(BigDecimal avg7) {
        this.avg7 = avg7;
    }

    public BigDecimal getAvg30() {
        return avg30;
    }

    public void setAvg30(BigDecimal avg30) {
        this.avg30 = avg30;
    }

    public LocalDate getSourceUpdatedOn() {
        return sourceUpdatedOn;
    }

    public void setSourceUpdatedOn(LocalDate sourceUpdatedOn) {
        this.sourceUpdatedOn = sourceUpdatedOn;
    }

    public Instant getObservedAt() {
        return observedAt;
    }

    public void setObservedAt(Instant observedAt) {
        this.observedAt = observedAt;
    }
}
