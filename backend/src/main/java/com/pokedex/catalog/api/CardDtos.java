package com.pokedex.catalog.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** API-boundary shapes for the catalog. Entities are never serialized directly. */
public final class CardDtos {

    private CardDtos() {
    }

    public record CardSetDto(String id, String name, String series, Integer total, LocalDate releaseDate,
                             String logoUrl, String symbolUrl) {
    }

    /**
     * One printing's current price from one source. {@code valuation} is the figure the
     * app actually values a copy at, resolved server-side so the client never has to
     * re-implement the market/mid/trend fallback.
     */
    public record PriceDto(String printingCode, String printingLabel, String sourceCode, String currency,
                           BigDecimal low, BigDecimal mid, BigDecimal high, BigDecimal market,
                           BigDecimal trend, BigDecimal avg1, BigDecimal avg7, BigDecimal avg30,
                           BigDecimal valuation, LocalDate sourceUpdatedOn) {
    }

    /** Search-result shape: enough to render a card tile without a second request. */
    public record CardSummaryDto(String id, String name, String number, String rarity, String imageSmall,
                                 String setId, String setName, LocalDate setReleaseDate,
                                 BigDecimal topMarketPrice, List<PriceDto> prices) {
    }

    public record CardDetailDto(String id, String name, String number, String rarity, String supertype,
                                List<String> subtypes, String artist, String imageSmall, String imageLarge,
                                CardSetDto set, List<PriceDto> prices) {
    }

    /** Minimal envelope so the client can drive pagination without Spring's Page shape. */
    public record PageDto<T>(List<T> items, int page, int pageSize, long totalItems, int totalPages) {
    }
}
