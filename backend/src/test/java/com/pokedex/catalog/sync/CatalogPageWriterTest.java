package com.pokedex.catalog.sync;

import com.pokedex.PostgresTestBase;
import com.pokedex.catalog.Card;
import com.pokedex.catalog.CardPrice;
import com.pokedex.catalog.CardPriceRepository;
import com.pokedex.catalog.CardRepository;
import com.pokedex.catalog.CardSetRepository;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.CardPayload;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.SetPayload;
import com.pokedex.core.lookup.PriceSource;
import com.pokedex.core.lookup.PrintingTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Covers the upstream-payload to database mapping. This is where a Phase 1 bug does
 * the most damage: every later trend signal reads these rows, so a price silently
 * stored as zero or filed under the wrong printing corrupts everything downstream.
 */
class CatalogPageWriterTest extends PostgresTestBase {

    @Autowired
    CatalogPageWriter writer;
    @Autowired
    CardRepository cards;
    @Autowired
    CardSetRepository sets;
    @Autowired
    CardPriceRepository prices;
    @Autowired
    PrintingTypeRepository printingTypes;

    @BeforeEach
    void clean() {
        prices.deleteAll();
        cards.deleteAll();
        sets.deleteAll();
    }

    private static SetPayload setPayload(String id) {
        return new SetPayload(id, "Gym Challenge", "Gym", 132, 132, "2000/10/16",
                new SetPayload.Images("symbol.png", "logo.png"));
    }

    private static CardPayload cardPayload(String id, CardPayload.TcgPlayer tcg, CardPayload.CardMarket cm) {
        return new CardPayload(id, "Blaine's Charizard", "2", "Rare Holo", "Pokémon",
                List.of("Stage 2"), "Ken Sugimori",
                new CardPayload.Images("small.png", "large.png"),
                setPayload("gym2"), tcg, cm);
    }

    @Test
    void writesSetsWithParsedReleaseDate() {
        writer.writeSets(List.of(setPayload("gym2")));

        assertThat(sets.findById("gym2")).hasValueSatisfying(set -> {
            assertThat(set.getName()).isEqualTo("Gym Challenge");
            // Upstream sends "2000/10/16", which no standard parser accepts by default.
            assertThat(set.getReleaseDate()).isEqualTo(LocalDate.of(2000, 10, 16));
        });
    }

    @Test
    void writesOneTcgplayerRowPerPrintingVariant() {
        writer.writeSets(List.of(setPayload("gym2")));
        var tcg = new CardPayload.TcgPlayer("url", "2026/07/21", Map.of(
                "1stEditionHolofoil", new CardPayload.TcgPlayer.PriceBlock(
                        new BigDecimal("696.69"), new BigDecimal("1899.99"),
                        new BigDecimal("2140.00"), new BigDecimal("699.99"), null),
                "unlimitedHolofoil", new CardPayload.TcgPlayer.PriceBlock(
                        new BigDecimal("438.70"), new BigDecimal("599.99"),
                        new BigDecimal("1499.99"), new BigDecimal("573.82"), null)));

        writer.writeCards(List.of(cardPayload("gym2-2", tcg, null)));

        List<CardPrice> stored = prices.findByCardId("gym2-2");
        assertThat(stored).hasSize(2);
        assertThat(stored).allSatisfy(p ->
                assertThat(p.getSourceCode().getCode()).isEqualTo(PriceSource.TCGPLAYER));

        CardPrice firstEd = stored.stream()
                .filter(p -> p.getPrintingCode().getCode().equals("1stEditionHolofoil"))
                .findFirst().orElseThrow();
        assertThat(firstEd.getMarket()).isEqualByComparingTo("699.99");
        assertThat(firstEd.getSourceUpdatedOn()).isEqualTo(LocalDate.of(2026, 7, 21));
        // valuationPrice() prefers market over mid; mid here is nearly 3x market, so a
        // wrong preference would be very visible in the portfolio total.
        assertThat(firstEd.valuationPrice()).isEqualByComparingTo("699.99");
    }

    @Test
    void dropsCardmarketReverseHoloBlockWhenItIsAllZeroes() {
        writer.writeSets(List.of(setPayload("gym2")));
        // A non-reverse-holo card still comes back with a full reverseHolo* block of
        // zeroes. Storing those as real prices would drag every later average toward
        // zero and invent a crash that never happened.
        var cm = new CardPayload.CardMarket("url", "2026/07/01",
                new CardPayload.CardMarket.Prices(
                        new BigDecimal("643.27"), new BigDecimal("70.00"), new BigDecimal("630.65"),
                        new BigDecimal("259.00"), new BigDecimal("366.00"), new BigDecimal("531.89"),
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));

        writer.writeCards(List.of(cardPayload("gym2-2", null, cm)));

        List<CardPrice> stored = prices.findByCardId("gym2-2");
        assertThat(stored).hasSize(1);
        CardPrice price = stored.getFirst();
        assertThat(price.getPrintingCode().getCode()).isEqualTo("normal");
        assertThat(price.getAvg7()).isEqualByComparingTo("366.00");
        assertThat(price.getAvg30()).isEqualByComparingTo("531.89");
    }

    @Test
    void registersUnknownPrintingVariantsInsteadOfFailing() {
        writer.writeSets(List.of(setPayload("gym2")));
        // pokemontcg.io can introduce a printing key at any time. The sync must absorb
        // it — dying on an unrecognised holo variant would stall the whole catalog.
        var tcg = new CardPayload.TcgPlayer("url", "2026/07/21", Map.of(
                "someFutureFoilTreatment", new CardPayload.TcgPlayer.PriceBlock(
                        null, null, null, new BigDecimal("12.34"), null)));

        writer.writeCards(List.of(cardPayload("gym2-2", tcg, null)));

        assertThat(printingTypes.findById("someFutureFoilTreatment"))
                .hasValueSatisfying(t -> assertThat(t.getLabel()).isEqualTo("Some Future Foil Treatment"));
        assertThat(prices.findByCardId("gym2-2")).singleElement()
                .satisfies(p -> assertThat(p.getMarket()).isEqualByComparingTo("12.34"));
    }

    @Test
    void reSyncUpdatesRowsRatherThanDuplicatingThem() {
        writer.writeSets(List.of(setPayload("gym2")));
        var first = new CardPayload.TcgPlayer("url", "2026/07/20", Map.of(
                "holofoil", new CardPayload.TcgPlayer.PriceBlock(null, null, null, new BigDecimal("100.00"), null)));
        var second = new CardPayload.TcgPlayer("url", "2026/07/21", Map.of(
                "holofoil", new CardPayload.TcgPlayer.PriceBlock(null, null, null, new BigDecimal("110.00"), null)));

        writer.writeCards(List.of(cardPayload("gym2-2", first, null)));
        writer.writeCards(List.of(cardPayload("gym2-2", second, null)));

        assertThat(cards.count()).isEqualTo(1);
        assertThat(prices.findByCardId("gym2-2")).singleElement()
                .satisfies(p -> assertThat(p.getMarket()).isEqualByComparingTo("110.00"));
    }

    @Test
    void createsStubSetWhenCardArrivesBeforeItsSetIsPublished() {
        // Happens around release day: /cards lists a card whose set /sets does not
        // return yet. Skipping the card would silently lose new releases.
        var payload = cardPayload("sv9-1", null, null);

        writer.writeCards(List.of(payload));

        assertThat(sets.findById("gym2")).isPresent();
        assertThat(cards.findByIdWithSet("sv9-1")).isPresent();
    }
}
