package com.pokedex.signals.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class SignalDtos {

    private SignalDtos() {
    }

    /** One component's contribution, with its reasoning shown rather than hidden. */
    public record ComponentBreakdownDto(
            String code,
            String label,
            BigDecimal weight,
            /* Null means the component could not be computed — not that it scored zero. */
            BigDecimal score,
            String explanation) {
    }

    public record OpportunityDto(
            String cardId,
            String cardName,
            String cardNumber,
            String setId,
            String setName,
            LocalDate setReleaseDate,
            String rarity,
            String imageSmall,
            String printingCode,
            String printingLabel,
            BigDecimal currentPrice,
            BigDecimal peak180,
            BigDecimal compositeScore,
            String confidence,
            int observedDays,
            boolean owned,
            boolean watched,
            /* One sentence assembled from the components that actually fired. */
            String summary,
            List<ComponentBreakdownDto> components) {
    }

    public record OpportunityPageDto(
            List<OpportunityDto> items,
            int page,
            int pageSize,
            long totalItems,
            int totalPages,
            /* Metrics staleness, so the board can say when it was last recomputed. */
            LocalDate computedOn,
            int scoredPrintings) {
    }

    public record WatchlistRequest(
            @NotBlank String cardId,
            @NotBlank String printingCode,
            @Size(max = 500) String note,
            @PositiveOrZero BigDecimal targetPrice) {
    }

    public record WatchlistItemDto(
            long id,
            String cardId,
            String cardName,
            String setName,
            String imageSmall,
            String printingCode,
            String printingLabel,
            String note,
            BigDecimal targetPrice,
            BigDecimal currentPrice,
            BigDecimal compositeScore,
            String confidence,
            /* True when the card has fallen to or below the price the user set. */
            boolean targetMet) {
    }

    public record SignalWeightDto(
            String code,
            String label,
            BigDecimal weight,
            boolean enabled,
            String description) {
    }
}
