package com.pokedex.catalog.api;

import com.pokedex.PostgresTestBase;
import com.pokedex.catalog.CardPriceRepository;
import com.pokedex.catalog.CardRepository;
import com.pokedex.catalog.CardSetRepository;
import com.pokedex.catalog.sync.CatalogPageWriter;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.CardPayload;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.SetPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CardServiceTest extends PostgresTestBase {

    @Autowired
    CardService service;
    @Autowired
    CatalogPageWriter writer;
    @Autowired
    CardRepository cards;
    @Autowired
    CardSetRepository sets;
    @Autowired
    CardPriceRepository prices;

    @BeforeEach
    void seed() {
        prices.deleteAll();
        cards.deleteAll();
        sets.deleteAll();

        writer.writeSets(List.of(
                new SetPayload("base1", "Base", "Base", 102, 102, "1999/01/09", null),
                new SetPayload("gym2", "Gym Challenge", "Gym", 132, 132, "2000/10/16", null)));
        writer.writeCards(List.of(
                card("base1-4", "Charizard", "base1", new BigDecimal("300.00")),
                card("base1-58", "Pikachu", "base1", new BigDecimal("5.00")),
                card("gym2-2", "Blaine's Charizard", "gym2", new BigDecimal("699.99"))));
    }

    private static CardPayload card(String id, String name, String setId, BigDecimal market) {
        var tcg = new CardPayload.TcgPlayer("url", "2026/07/21", Map.of(
                "holofoil", new CardPayload.TcgPlayer.PriceBlock(null, null, null, market, null)));
        return new CardPayload(id, name, "1", "Rare Holo", "Pokémon", List.of(), "Artist", null,
                new SetPayload(setId, setId, null, null, null, null, null), tcg, null);
    }

    @Test
    void unfilteredSearchReturnsEverything() {
        // Regression: both filters used to be bound as null, and Postgres cannot infer
        // a type for a bare null parameter — lower(:name) failed with
        // "function lower(bytea) does not exist" on every unfiltered search, which is
        // the very first request the app makes.
        var result = service.search(null, null, 0, 24);

        assertThat(result.totalItems()).isEqualTo(3);
        assertThat(result.items()).extracting("name")
                .containsExactlyInAnyOrder("Charizard", "Pikachu", "Blaine's Charizard");
    }

    @Test
    void blankFiltersBehaveTheSameAsAbsentOnes() {
        assertThat(service.search("", "  ", 0, 24).totalItems()).isEqualTo(3);
    }

    @Test
    void nameSearchIsCaseInsensitiveAndMatchesSubstrings() {
        var result = service.search("charizard", null, 0, 24);

        assertThat(result.items()).extracting("name")
                .containsExactlyInAnyOrder("Charizard", "Blaine's Charizard");
    }

    @Test
    void wildcardsInTheSearchTermAreTreatedAsLiteralText() {
        // Unescaped, "%" would match every card in the catalog rather than none.
        assertThat(service.search("%", null, 0, 24).totalItems()).isZero();
        assertThat(service.search("_", null, 0, 24).totalItems()).isZero();
    }

    @Test
    void setFilterNarrowsToThatSet() {
        var result = service.search(null, "gym2", 0, 24);

        assertThat(result.items()).singleElement()
                .satisfies(c -> assertThat(c.name()).isEqualTo("Blaine's Charizard"));
    }

    @Test
    void summaryCarriesTheHighestTcgplayerValuation() {
        var result = service.search("Blaine", null, 0, 24);

        assertThat(result.items()).singleElement()
                .satisfies(c -> assertThat(c.topMarketPrice()).isEqualByComparingTo("699.99"));
    }

    @Test
    void pageSizeIsClampedSoOneRequestCannotAskForTheWholeCatalog() {
        assertThat(service.search(null, null, 0, 10_000).pageSize()).isEqualTo(100);
    }
}
