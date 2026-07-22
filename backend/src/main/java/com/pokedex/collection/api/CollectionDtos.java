package com.pokedex.collection.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class CollectionDtos {

    private CollectionDtos() {
    }

    /** Create/update payload. */
    public record HoldingRequest(
            @NotBlank String cardId,
            @NotBlank String printingCode,
            @NotBlank String conditionCode,
            @Min(1) int quantity,
            /* Null means "no purchase price recorded" — distinct from zero. */
            @PositiveOrZero BigDecimal acquiredPrice,
            LocalDate acquiredDate,
            @Size(max = 500) String notes) {
    }

    /**
     * A holding with its valuation resolved.
     *
     * <p>{@code marketValue} is null, not zero, when the card has no TCGplayer price for
     * that printing — an unpriced card is an unknown, and folding it in as zero would
     * quietly understate the collection.
     */
    public record HoldingDto(
            long id,
            String cardId,
            String cardName,
            String cardNumber,
            String setName,
            String imageSmall,
            String printingCode,
            String printingLabel,
            String conditionCode,
            String conditionLabel,
            String conditionAbbreviation,
            int quantity,
            BigDecimal acquiredPrice,
            LocalDate acquiredDate,
            String notes,
            /* Per-copy Near Mint market price before the condition multiplier. */
            BigDecimal unitMarketPrice,
            /* Per-copy price after the condition multiplier. */
            BigDecimal adjustedUnitPrice,
            BigDecimal marketValue,
            BigDecimal costBasis,
            BigDecimal gainLoss,
            BigDecimal gainLossPercent) {
    }

    /**
     * Portfolio totals.
     *
     * <p>The gain/loss fields deliberately cover only holdings that have <em>both</em> a
     * cost basis and a market price. Subtracting a partial cost basis from a full market
     * value would report pack pulls and untracked trades as pure profit, inflating the
     * number without any warning that it had happened. {@code holdingsWithoutCost} and
     * {@code unpricedHoldings} exist so the UI can say what was left out.
     */
    public record PortfolioSummaryDto(
            BigDecimal totalMarketValue,
            BigDecimal totalCostBasis,
            BigDecimal unrealizedGainLoss,
            BigDecimal unrealizedGainLossPercent,
            /* Market value of only those holdings that also have a cost basis. */
            BigDecimal comparableMarketValue,
            int totalCopies,
            int distinctCards,
            int holdingCount,
            int holdingsWithoutCost,
            int unpricedHoldings) {
    }

    public record CollectionViewDto(PortfolioSummaryDto summary, List<HoldingDto> holdings) {
    }
}
