package com.pokedex.signals;

import com.pokedex.PostgresTestBase;
import com.pokedex.catalog.sync.CatalogPageWriter;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.CardPayload;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.SetPayload;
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
 * The metrics pipeline end to end, over real snapshot rows.
 *
 * <p>The scorers are unit-tested separately; what these cover is the layer between —
 * whether the SQL hands them honest inputs. That is where the engine's worst failure
 * mode lives, because aggregates over a single row are arithmetically valid and
 * completely meaningless, and nothing downstream can tell the difference.
 */
class MetricsServiceTest extends PostgresTestBase {

    @Autowired
    MetricsService metrics;
    @Autowired
    CatalogPageWriter writer;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void seed() {
        writer.writeSets(List.of(
                new SetPayload("sv3", "Obsidian Flames", "Scarlet & Violet", 197, 230,
                        LocalDate.now().minusMonths(18).toString().replace('-', '/'), null)));
        writer.writeCards(List.of(card("sv3-1", "Charizard ex", "125.00")));
    }

    private static CardPayload card(String id, String name, String market) {
        var tcg = new CardPayload.TcgPlayer("url", "2026/07/21", Map.of(
                "holofoil", new CardPayload.TcgPlayer.PriceBlock(
                        new BigDecimal("100.00"), new BigDecimal(market), new BigDecimal("150.00"),
                        new BigDecimal(market), null)));
        return new CardPayload(id, name, "1", "Double Rare", "Pokémon", List.of(), "Artist", null,
                new SetPayload("sv3", "Obsidian Flames", null, null, null, null, null), tcg, null);
    }

    /** Writes one observed day at the given price. */
    private void snapshot(LocalDate day, String value) {
        jdbc.update("""
                insert into price_snapshot (card_id, printing_code, source_code, captured_on, market, low, high)
                values ('sv3-1', 'holofoil', 'tcgplayer', ?, ?::numeric, ?::numeric, ?::numeric)
                on conflict (card_id, printing_code, source_code, captured_on) do update
                    set market = excluded.market
                """, day, value, value, value);
    }

    private Map<String, Object> metricsRow() {
        return jdbc.queryForMap("select * from card_metrics where card_id = 'sv3-1'");
    }

    /** jsonb arrives from queryForMap as a PGobject, not a String. */
    private Map<String, ComponentScore> breakdown() {
        Object raw = metricsRow().get("components");
        return BreakdownJson.deserialise(raw == null ? null : raw.toString());
    }

    @Test
    void aSingleObservationProducesNoPeakAverageOrTrend() {
        // The bug this pins: with one day of history the card's price is trivially its
        // own 180-day peak, so a naive pipeline reports a confident "0% off its high"
        // and a decisive "flat momentum" — three components firing with authority off
        // one row. Every window statistic must be null until it is earned.
        snapshot(LocalDate.now(), "125.00");

        metrics.recompute();

        var row = metricsRow();
        assertThat(row.get("peak_180")).isNull();
        assertThat(row.get("peak_90")).isNull();
        assertThat(row.get("ma7")).isNull();
        assertThat(row.get("ma30")).isNull();
        assertThat(row.get("slope_30")).isNull();
        assertThat(row.get("volatility")).isNull();
        assertThat(row.get("observed_days")).isEqualTo(1);
    }

    @Test
    void theDiscountComponentStaysUncomputedOnDayOne() {
        snapshot(LocalDate.now(), "125.00");

        metrics.recompute();

        var breakdown = breakdown();
        assertThat(breakdown.get("discount_from_peak").isComputable()).isFalse();
        // The structural components have no such dependency and should still fire, which
        // is what keeps the board from being entirely empty on day one.
        assertThat(breakdown.get("supply_cycle").isComputable()).isTrue();
        assertThat(breakdown.get("scarcity").isComputable()).isTrue();
    }

    @Test
    void confidenceIsLowWhileHistoryIsThin() {
        snapshot(LocalDate.now(), "125.00");

        metrics.recompute();

        assertThat(metricsRow().get("confidence")).isIn("LOW", "VERY_LOW");
    }

    @Test
    void aFullWindowOfObservationsUnlocksTheRealStatistics() {
        // 40 days of a steady decline from 200 to about 122.
        for (int d = 40; d >= 0; d--) {
            snapshot(LocalDate.now().minusDays(d), String.valueOf(200 - (40 - d) * 2));
        }

        metrics.recompute();

        var row = metricsRow();
        assertThat(row.get("peak_180")).isNotNull();
        assertThat(row.get("ma7")).isNotNull();
        assertThat(row.get("ma30")).isNotNull();
        assertThat((BigDecimal) row.get("peak_180")).isEqualByComparingTo("200.00");
        // Falling steadily, so the fitted slope must be negative.
        assertThat((BigDecimal) row.get("slope_30")).isNegative();
        assertThat(row.get("observed_days")).isEqualTo(41);

        var breakdown = breakdown();
        assertThat(breakdown.get("discount_from_peak").isComputable()).isTrue();
        assertThat(breakdown.get("momentum").isComputable()).isTrue();
    }

    @Test
    void aRecoveringCardScoresAboveAStillFallingOne() {
        // The V-shape: down hard, then turning up over the last fortnight.
        for (int d = 60; d > 14; d--) {
            snapshot(LocalDate.now().minusDays(d), String.valueOf(300 - (60 - d) * 3));
        }
        for (int d = 14; d >= 0; d--) {
            snapshot(LocalDate.now().minusDays(d), String.valueOf(162 + (14 - d) * 4));
        }

        metrics.recompute();

        var breakdown = breakdown();
        var momentum = breakdown.get("momentum");
        assertThat(momentum.isComputable()).isTrue();
        // Short average now above the long one: the reversal the engine hunts for.
        assertThat(momentum.value()).isGreaterThan(new BigDecimal("50"));
    }

    @Test
    void recomputeIsIdempotent() {
        snapshot(LocalDate.now(), "125.00");

        metrics.recompute();
        metrics.recompute();

        assertThat(jdbc.queryForObject("select count(*) from card_metrics", Integer.class)).isEqualTo(1);
    }

    @Test
    void cardsWithNoSnapshotsAreNotScoredAtAll() {
        // No history means no row, rather than a row scored from nothing.
        metrics.recompute();

        assertThat(jdbc.queryForObject("select count(*) from card_metrics", Integer.class)).isZero();
    }
}
