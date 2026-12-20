package com.pokedex.pricing;

import com.pokedex.PostgresTestBase;
import com.pokedex.catalog.sync.CatalogPageWriter;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.CardPayload;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.SetPayload;
import com.pokedex.collection.api.CollectionDtos.HoldingRequest;
import com.pokedex.collection.api.CollectionService;
import com.pokedex.pricing.api.HistoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The snapshot job is the foundation every Phase 4 signal is computed from. A bug here
 * doesn't show up as a crash — it shows up months later as a trend line that was never
 * real, which is why idempotency and the price floor are pinned down now.
 */
class PriceSnapshotServiceTest extends PostgresTestBase {

    @Autowired
    PriceSnapshotService snapshots;
    @Autowired
    HistoryService history;
    @Autowired
    CollectionService collection;
    @Autowired
    CatalogPageWriter writer;
    @Autowired
    JdbcTemplate jdbc;

    // HistoryService reads back a window ending at LocalDate.now(), so a fixed date
    // falls out of that window once it is more than 30 days old.
    private static final LocalDate DAY = LocalDate.now();

    @BeforeEach
    void seed() {
        writer.writeSets(List.of(new SetPayload("base1", "Base", "Base", 102, 102, "1999/01/09", null)));
        writer.writeCards(List.of(
                card("base1-4", "Charizard", "holofoil", "100.00"),
                card("base1-58", "Pikachu", "normal", "5.00"),
                card("base1-99", "Bulk Common", "normal", "0.12")));
    }

    private static CardPayload card(String id, String name, String printing, String market) {
        var tcg = new CardPayload.TcgPlayer("url", "2026/07/21", Map.of(
                printing, new CardPayload.TcgPlayer.PriceBlock(
                        null, null, null, new BigDecimal(market), null)));
        return new CardPayload(id, name, "1", "Rare", "Pokémon", List.of(), "Artist", null,
                new SetPayload("base1", "Base", null, null, null, null, null), tcg, null);
    }

    private int snapshotRows() {
        return jdbc.queryForObject("select count(*) from price_snapshot", Integer.class);
    }

    @Test
    void capturesCardsAtOrAboveThePriceFloor() {
        snapshots.capturePrices(DAY);

        // $100 and $5 qualify; the 12-cent bulk common does not.
        List<String> captured = jdbc.queryForList(
                "select card_id from price_snapshot order by card_id", String.class);
        assertThat(captured).containsExactly("base1-4", "base1-58");
    }

    @Test
    void alwaysCapturesOwnedCardsEvenBelowTheFloor() {
        // A 12-cent card in your binder is still worth a history; the floor exists to
        // keep bulk you don't own out of the table, not to blind the app to what you have.
        collection.add(new HoldingRequest("base1-99", "normal", "NEAR_MINT", 1,
                new BigDecimal("0.10"), null, null));

        snapshots.capturePrices(DAY);

        assertThat(jdbc.queryForList("select card_id from price_snapshot", String.class))
                .contains("base1-99");
    }

    @Test
    void reRunningTheSameDayOverwritesRatherThanDuplicating() {
        snapshots.capturePrices(DAY);
        int afterFirst = snapshotRows();

        // Price moves, job runs again the same day (a retry, or a manual trigger).
        writer.writeCards(List.of(card("base1-4", "Charizard", "holofoil", "125.00")));
        snapshots.capturePrices(DAY);

        assertThat(snapshotRows()).isEqualTo(afterFirst);
        assertThat(jdbc.queryForObject(
                "select market from price_snapshot where card_id='base1-4' and captured_on=?",
                BigDecimal.class, DAY)).isEqualByComparingTo("125.00");
    }

    @Test
    void separateDaysAccumulateIntoASeries() {
        snapshots.capturePrices(DAY.minusDays(2));
        writer.writeCards(List.of(card("base1-4", "Charizard", "holofoil", "110.00")));
        snapshots.capturePrices(DAY.minusDays(1));
        writer.writeCards(List.of(card("base1-4", "Charizard", "holofoil", "120.00")));
        snapshots.capturePrices(DAY);

        var result = history.cardHistory("base1-4", "tcgplayer", 30);

        assertThat(result.observedDays()).isEqualTo(3);
        assertThat(result.series()).singleElement().satisfies(s -> {
            assertThat(s.printingCode()).isEqualTo("holofoil");
            assertThat(s.points()).extracting("value")
                    .containsExactly(new BigDecimal("100.00"), new BigDecimal("110.00"), new BigDecimal("120.00"));
        });
    }

    @Test
    void historyForACardWithNoSnapshotsIsEmptyRatherThanAnError() {
        // The normal state on day one. The UI needs to say "no history yet", which it
        // cannot do if this throws.
        var result = history.cardHistory("base1-4", "tcgplayer", 90);

        assertThat(result.observedDays()).isZero();
        assertThat(result.series()).isEmpty();
        assertThat(result.firstObserved()).isNull();
    }

    @Test
    void portfolioSnapshotRecordsComparableValueSeparatelyFromTotal() {
        collection.add(new HoldingRequest("base1-4", "holofoil", "NEAR_MINT", 1,
                new BigDecimal("60.00"), null, null));
        // A pack pull: counts toward value, must not count toward gain.
        collection.add(new HoldingRequest("base1-58", "normal", "NEAR_MINT", 2, null, null, null));

        snapshots.captureAll(DAY);

        var point = history.portfolioHistory(30).points().getFirst();
        assertThat(point.marketValue()).isEqualByComparingTo("110.00");        // 100 + 2x5
        assertThat(point.costBasis()).isEqualByComparingTo("60.00");
        assertThat(point.comparableMarketValue()).isEqualByComparingTo("100.00");
        // 100 - 60, NOT 110 - 60. The pack pull is not profit.
        assertThat(point.gainLoss()).isEqualByComparingTo("40.00");
    }

    @Test
    void conditionMultiplierIsAppliedInThePortfolioSnapshot() {
        collection.add(new HoldingRequest("base1-4", "holofoil", "MODERATELY_PLAYED", 2,
                new BigDecimal("50.00"), null, null));

        snapshots.captureAll(DAY);

        // 100 x 0.700 = 70 per copy, x2 = 140. Matching the live summary exactly matters:
        // a chart that disagrees with the header is worse than no chart.
        assertThat(history.portfolioHistory(30).points().getFirst().marketValue())
                .isEqualByComparingTo("140.00");
    }

    @Test
    void emptyCollectionRecordsNoPortfolioRow() {
        snapshots.captureAll(DAY);

        // Otherwise an untouched install accrues a flat $0 line forever.
        assertThat(history.portfolioHistory(30).points()).isEmpty();
    }

    @Test
    void rerunningPortfolioCaptureOverwritesTheSameDay() {
        collection.add(new HoldingRequest("base1-4", "holofoil", "NEAR_MINT", 1,
                new BigDecimal("60.00"), null, null));
        snapshots.captureAll(DAY);

        collection.add(new HoldingRequest("base1-58", "normal", "NEAR_MINT", 1,
                new BigDecimal("2.00"), null, null));
        snapshots.captureAll(DAY);

        var points = history.portfolioHistory(30).points();
        assertThat(points).hasSize(1);
        assertThat(points.getFirst().marketValue()).isEqualByComparingTo("105.00");
    }
}
