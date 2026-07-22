package com.pokedex.catalog.sync.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The slice of the pokemontcg.io v2 payload we actually consume. Everything is
 * {@code @JsonIgnoreProperties(ignoreUnknown = true)} because the upstream schema
 * grows without notice and a new field must never break a sync.
 */
public final class PokemonTcgResponses {

    private PokemonTcgResponses() {
    }

    /**
     * The /cards and /sets envelopes are separate concrete records rather than one
     * generic {@code Page<T>}: records are final, so a generic envelope cannot be
     * given the reifiable subtype that {@code ParameterizedTypeReference} needs.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CardPage(List<CardPayload> data, int page, int pageSize, int count, int totalCount) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SetPage(List<SetPayload> data, int page, int pageSize, int count, int totalCount) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SetPayload(
            String id,
            String name,
            String series,
            Integer printedTotal,
            Integer total,
            /* ISO-ish but slash-separated: "1999/08/14". Parsed by the sync service. */
            String releaseDate,
            Images images) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Images(String symbol, String logo) {
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CardPayload(
            String id,
            String name,
            String number,
            String rarity,
            String supertype,
            List<String> subtypes,
            String artist,
            Images images,
            SetPayload set,
            TcgPlayer tcgplayer,
            CardMarket cardmarket) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record Images(String small, String large) {
        }

        /**
         * {@code prices} is keyed by printing variant ("normal", "1stEditionHolofoil",
         * ...). The key set is open-ended, which is why printing_type is a lookup table
         * the sync can append to rather than a Java enum.
         */
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record TcgPlayer(String url, String updatedAt, Map<String, PriceBlock> prices) {

            @JsonIgnoreProperties(ignoreUnknown = true)
            public record PriceBlock(
                    BigDecimal low,
                    BigDecimal mid,
                    BigDecimal high,
                    BigDecimal market,
                    BigDecimal directLow) {
            }
        }

        /**
         * Cardmarket reports one price block per card rather than per printing, plus
         * separate reverse-holo figures. The avg1/avg7/avg30 rolling averages are the
         * reason this source is worth ingesting at all: they give the momentum signal
         * real input before we have accumulated any history of our own.
         */
        @JsonIgnoreProperties(ignoreUnknown = true)
        public record CardMarket(String url, String updatedAt, Prices prices) {

            @JsonIgnoreProperties(ignoreUnknown = true)
            public record Prices(
                    BigDecimal averageSellPrice,
                    BigDecimal lowPrice,
                    BigDecimal trendPrice,
                    BigDecimal avg1,
                    BigDecimal avg7,
                    BigDecimal avg30,
                    BigDecimal reverseHoloSell,
                    BigDecimal reverseHoloLow,
                    BigDecimal reverseHoloTrend,
                    BigDecimal reverseHoloAvg1,
                    BigDecimal reverseHoloAvg7,
                    BigDecimal reverseHoloAvg30) {
            }
        }
    }
}
