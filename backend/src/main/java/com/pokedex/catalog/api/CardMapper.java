package com.pokedex.catalog.api;

import com.pokedex.catalog.Card;
import com.pokedex.catalog.CardPrice;
import com.pokedex.catalog.CardSet;
import com.pokedex.catalog.api.CardDtos.CardDetailDto;
import com.pokedex.catalog.api.CardDtos.CardSetDto;
import com.pokedex.catalog.api.CardDtos.CardSummaryDto;
import com.pokedex.catalog.api.CardDtos.PriceDto;
import com.pokedex.core.lookup.PriceSource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Entity to DTO translation for the catalog. Kept out of the controllers. */
@Component
public class CardMapper {

    public CardSetDto toDto(CardSet set) {
        return new CardSetDto(set.getId(), set.getName(), set.getSeries(), set.getTotal(),
                set.getReleaseDate(), set.getLogoUrl(), set.getSymbolUrl());
    }

    public PriceDto toDto(CardPrice price) {
        return new PriceDto(
                price.getPrintingCode().getCode(),
                price.getPrintingCode().getLabel(),
                price.getSourceCode().getCode(),
                price.getSourceCode().getCurrency(),
                price.getLow(), price.getMid(), price.getHigh(), price.getMarket(),
                price.getTrend(), price.getAvg1(), price.getAvg7(), price.getAvg30(),
                price.valuationPrice(), price.getSourceUpdatedOn());
    }

    public CardSummaryDto toSummary(Card card, List<CardPrice> prices) {
        List<PriceDto> priceDtos = prices.stream().map(this::toDto).toList();
        return new CardSummaryDto(card.getId(), card.getName(), card.getNumber(), card.getRarity(),
                card.getImageSmall(), card.getSet().getId(), card.getSet().getName(),
                card.getSet().getReleaseDate(), headlinePrice(prices), priceDtos);
    }

    public CardDetailDto toDetail(Card card, List<CardPrice> prices) {
        return new CardDetailDto(card.getId(), card.getName(), card.getNumber(), card.getRarity(),
                card.getSupertype(), splitSubtypes(card.getSubtypes()), card.getArtist(),
                card.getImageSmall(), card.getImageLarge(), toDto(card.getSet()),
                prices.stream().map(this::toDto).toList());
    }

    /**
     * The single number shown on a search tile: the highest TCGplayer valuation across
     * this card's printings. Highest rather than average because a 1st-edition holo and
     * its unlimited reprint are wildly different cards to a collector, and averaging
     * them describes neither. TCGplayer only, so the figure is always USD.
     */
    private BigDecimal headlinePrice(List<CardPrice> prices) {
        return prices.stream()
                .filter(p -> PriceSource.TCGPLAYER.equals(p.getSourceCode().getCode()))
                .map(CardPrice::valuationPrice)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
    }

    private List<String> splitSubtypes(String subtypes) {
        if (subtypes == null || subtypes.isBlank()) {
            return List.of();
        }
        return List.of(subtypes.split(","));
    }
}
