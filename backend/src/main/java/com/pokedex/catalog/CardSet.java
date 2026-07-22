package com.pokedex.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A Pokemon TCG set. {@code releaseDate} matters beyond display: the supply-cycle
 * component of the signal engine reads it to judge how long a set has been out of
 * print.
 */
@Entity
@Table(name = "card_set")
public class CardSet {

    @Id
    private String id;

    @Column(nullable = false)
    private String name;

    private String series;

    @Column(name = "printed_total")
    private Integer printedTotal;

    private Integer total;

    @Column(name = "release_date")
    private LocalDate releaseDate;

    @Column(name = "symbol_url")
    private String symbolUrl;

    @Column(name = "logo_url")
    private String logoUrl;

    @Column(name = "synced_at", nullable = false)
    private Instant syncedAt = Instant.now();

    protected CardSet() {
    }

    public CardSet(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSeries() {
        return series;
    }

    public void setSeries(String series) {
        this.series = series;
    }

    public Integer getPrintedTotal() {
        return printedTotal;
    }

    public void setPrintedTotal(Integer printedTotal) {
        this.printedTotal = printedTotal;
    }

    public Integer getTotal() {
        return total;
    }

    public void setTotal(Integer total) {
        this.total = total;
    }

    public LocalDate getReleaseDate() {
        return releaseDate;
    }

    public void setReleaseDate(LocalDate releaseDate) {
        this.releaseDate = releaseDate;
    }

    public String getSymbolUrl() {
        return symbolUrl;
    }

    public void setSymbolUrl(String symbolUrl) {
        this.symbolUrl = symbolUrl;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public Instant getSyncedAt() {
        return syncedAt;
    }

    public void setSyncedAt(Instant syncedAt) {
        this.syncedAt = syncedAt;
    }
}
