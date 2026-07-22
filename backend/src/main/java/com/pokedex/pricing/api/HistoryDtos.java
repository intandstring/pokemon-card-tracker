package com.pokedex.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class HistoryDtos {

    private HistoryDtos() {
    }

    /** One observed day for one printing. */
    public record PricePointDto(
            LocalDate capturedOn,
            BigDecimal value,
            BigDecimal low,
            BigDecimal high) {
    }

    /** A printing's series, kept separate because printings move independently. */
    public record PriceSeriesDto(
            String printingCode,
            String printingLabel,
            String sourceCode,
            String currency,
            List<PricePointDto> points) {
    }

    /**
     * A card's history plus an honest read on whether it means anything yet.
     *
     * <p>{@code observedDays} drives the UI's confidence messaging: two points make a
     * line, and a line drawn through two points looks exactly as authoritative as one
     * drawn through two hundred. Saying how thin the data is stops the chart from
     * overclaiming.
     */
    public record CardHistoryDto(
            String cardId,
            int observedDays,
            LocalDate firstObserved,
            LocalDate lastObserved,
            List<PriceSeriesDto> series) {
    }

    public record PortfolioPointDto(
            LocalDate capturedOn,
            BigDecimal marketValue,
            BigDecimal costBasis,
            BigDecimal comparableMarketValue,
            BigDecimal gainLoss,
            int totalCopies,
            int holdingCount) {
    }

    public record PortfolioHistoryDto(int observedDays, List<PortfolioPointDto> points) {
    }
}
