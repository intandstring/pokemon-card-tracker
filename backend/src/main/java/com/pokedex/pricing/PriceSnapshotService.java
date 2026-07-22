package com.pokedex.pricing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Copies the current prices in {@code card_price} into the append-only
 * {@code price_snapshot} history.
 *
 * <p>Snapshotting is separate from fetching: the catalog sync refreshes
 * {@code card_price} from pokemontcg.io, and this reads the result. That keeps a day's
 * history from costing a second crawl, and means a re-run never re-hits the API.
 *
 * <p>Written as one {@code INSERT … SELECT} rather than through JPA because a day is
 * tens of thousands of rows; loading those as entities to copy them field-for-field
 * would be slow for no benefit.
 */
@Service
public class PriceSnapshotService {

    private static final Logger log = LoggerFactory.getLogger(PriceSnapshotService.class);

    /**
     * Everything priced at or above this, in the source's own currency, plus every card
     * owned or watched regardless of price. Bulk commons would otherwise dominate the
     * table forever while never being worth a trend signal — but a 20-cent card in your
     * binder, or one you have explicitly asked to watch, is still worth tracking.
     */
    private final BigDecimal priceFloor;

    private final NamedParameterJdbcTemplate jdbc;

    public PriceSnapshotService(NamedParameterJdbcTemplate jdbc,
                                @Value("${pricing.snapshot.price-floor:1.00}") BigDecimal priceFloor) {
        this.jdbc = jdbc;
        this.priceFloor = priceFloor;
    }

    /**
     * Captures prices for {@code day}. Idempotent: re-running overwrites that day's rows
     * rather than duplicating or rejecting them, so a retried or manually triggered job
     * is always safe.
     */
    @Transactional
    public int capturePrices(LocalDate day) {
        String sql = """
                insert into price_snapshot (
                    card_id, printing_code, source_code, captured_on,
                    low, mid, high, market, direct_low,
                    trend, avg1, avg7, avg30, source_updated_on)
                select cp.card_id, cp.printing_code, cp.source_code, :capturedOn,
                       cp.low, cp.mid, cp.high, cp.market, cp.direct_low,
                       cp.trend, cp.avg1, cp.avg7, cp.avg30, cp.source_updated_on
                from card_price cp
                where coalesce(cp.market, cp.mid, cp.trend) >= :priceFloor
                   or exists (select 1 from holding h where h.card_id = cp.card_id)
                   -- Watching a card is an explicit request to track it, so it beats the
                   -- price floor too. Otherwise adding a cheap card to the watchlist
                   -- would build no history for exactly the card you asked about.
                   or exists (select 1 from watchlist_item w where w.card_id = cp.card_id)
                on conflict (card_id, printing_code, source_code, captured_on) do update set
                    low = excluded.low,
                    mid = excluded.mid,
                    high = excluded.high,
                    market = excluded.market,
                    direct_low = excluded.direct_low,
                    trend = excluded.trend,
                    avg1 = excluded.avg1,
                    avg7 = excluded.avg7,
                    avg30 = excluded.avg30,
                    source_updated_on = excluded.source_updated_on
                """;

        int rows = jdbc.update(sql, new MapSqlParameterSource()
                .addValue("capturedOn", day)
                .addValue("priceFloor", priceFloor));
        log.info("Captured {} price snapshot rows for {}", rows, day);
        return rows;
    }

    /**
     * Records what the collection was worth on {@code day}.
     *
     * <p>Mirrors the live portfolio summary exactly, including its central rule: gain is
     * only comparable across holdings that have both a cost basis and a price, so
     * {@code comparable_market_value} is stored beside the full market value rather than
     * being reconstructed later from a total that includes pack pulls.
     */
    @Transactional
    public void capturePortfolio(LocalDate day) {
        String sql = """
                with valued as (
                    select h.quantity,
                           h.card_id,
                           h.acquired_price,
                           cc.value_multiplier,
                           coalesce(cp.market, cp.mid) as unit_price
                    from holding h
                    join card_condition cc on cc.code = h.condition_code
                    left join card_price cp
                           on cp.card_id = h.card_id
                          and cp.printing_code = h.printing_code
                          and cp.source_code = 'tcgplayer'
                ),
                computed as (
                    select quantity,
                           card_id,
                           acquired_price,
                           case when unit_price is null then null
                                else round(unit_price * value_multiplier, 2) * quantity end as market_value,
                           case when acquired_price is null then null
                                else acquired_price * quantity end as cost_basis
                    from valued
                )
                insert into portfolio_snapshot (
                    captured_on, market_value, cost_basis, comparable_market_value,
                    total_copies, distinct_cards, holding_count, unpriced_holdings)
                select :capturedOn,
                       coalesce(sum(market_value), 0),
                       coalesce(sum(cost_basis), 0),
                       coalesce(sum(case when cost_basis is not null then market_value end), 0),
                       coalesce(sum(quantity), 0),
                       count(distinct card_id),
                       count(*),
                       count(*) filter (where market_value is null)
                from computed
                -- No holdings means no portfolio to record. Without this, an empty
                -- collection would accrue a row of zeroes every night and the value
                -- chart would open on a long flat line at $0.
                having count(*) > 0
                on conflict (captured_on) do update set
                    market_value = excluded.market_value,
                    cost_basis = excluded.cost_basis,
                    comparable_market_value = excluded.comparable_market_value,
                    total_copies = excluded.total_copies,
                    distinct_cards = excluded.distinct_cards,
                    holding_count = excluded.holding_count,
                    unpriced_holdings = excluded.unpriced_holdings
                """;

        jdbc.update(sql, new MapSqlParameterSource().addValue("capturedOn", day));
        log.info("Captured portfolio snapshot for {}", day);
    }

    /** One day's full capture: prices first, then the portfolio that depends on them. */
    public int captureAll(LocalDate day) {
        int rows = capturePrices(day);
        capturePortfolio(day);
        return rows;
    }
}
