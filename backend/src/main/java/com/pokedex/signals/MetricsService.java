package com.pokedex.signals;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Recomputes {@code card_metrics} from the price history.
 *
 * <p>The split is deliberate: window functions do the aggregation in Postgres, and the
 * scorers see only finished numbers. Pulling months of snapshots into the JVM to average
 * them would be slow, and — more importantly — it would tangle the statistics with the
 * judgement calls, leaving the judgement impossible to unit-test on its own.
 *
 * <p>Metrics are computed for TCGplayer only. It is the USD, per-printing source the
 * collection is valued against; Cardmarket rows feed in as an <em>input</em> (its rolling
 * averages) rather than producing a parallel set of euro-denominated scores.
 */
@Service
public class MetricsService {

    private static final Logger log = LoggerFactory.getLogger(MetricsService.class);

    private static final String VALUATION_SOURCE = "tcgplayer";

    /**
     * Minimum distinct observations before a window's statistics mean anything.
     *
     * <p>Without these the engine is at its most confident when it knows least: on day
     * one every card's price is trivially its own 180-day peak, so the discount
     * component reports a decisive "0% off its high", and a one-point average equals a
     * one-point average so momentum reports a decisive "flat". Three components would
     * fire with authority off a single row.
     */
    private static final int MIN_DAYS_SHORT = 3;
    private static final int MIN_DAYS_MEDIUM = 10;
    private static final int MIN_DAYS_LONG = 21;

    private final NamedParameterJdbcTemplate jdbc;
    private final SignalScorer scorer;

    public MetricsService(NamedParameterJdbcTemplate jdbc, SignalScorer scorer) {
        this.jdbc = jdbc;
        this.scorer = scorer;
    }

    /**
     * Every statistic the scorers need, in one pass.
     *
     * <p>{@code filter (where …)} computes each window in the same scan rather than
     * re-reading the table per window. {@code regr_slope} returns null below two points,
     * which is exactly the "not computable" signal the scorers expect.
     */
    private static final String AGGREGATE_SQL = """
            with base as (
                select ps.card_id, ps.printing_code, ps.captured_on,
                       coalesce(ps.market, ps.mid, ps.trend) as value
                from price_snapshot ps
                where ps.source_code = :source
                  and ps.captured_on >= current_date - 180
                  and coalesce(ps.market, ps.mid, ps.trend) is not null
            ),
            raw as (
                select card_id, printing_code,
                       count(distinct captured_on) as observed_days,
                       -- Days actually present in each window. Every aggregate below is
                       -- gated on these: an average, a peak or a slope computed from one
                       -- observation is arithmetically fine and completely meaningless,
                       -- and it would reach the scorers looking like real evidence.
                       count(distinct captured_on) filter (where captured_on >= current_date - 7)  as days_7,
                       count(distinct captured_on) filter (where captured_on >= current_date - 30) as days_30,
                       count(distinct captured_on) filter (where captured_on >= current_date - 90) as days_90,
                       max(value) filter (where captured_on >= current_date - 90)  as peak_90,
                       max(value)                                                   as peak_180,
                       avg(value) filter (where captured_on >= current_date - 7)   as ma7,
                       avg(value) filter (where captured_on >= current_date - 30)  as ma30,
                       avg(value) filter (where captured_on >= current_date - 90)  as ma90,
                       regr_slope(value, captured_on - current_date)
                           filter (where captured_on >= current_date - 30)          as raw_slope_30,
                       regr_slope(value, captured_on - current_date)
                           filter (where captured_on >= current_date - 90)          as raw_slope_90,
                       stddev_pop(value) filter (where captured_on >= current_date - 90) as sd_90,
                       (array_agg(value order by captured_on desc))[1]              as current_price,
                       (array_agg(value order by captured_on asc)
                           filter (where captured_on >= current_date - 30))[1]      as value_30d_ago
                from base
                group by card_id, printing_code
            ),
            agg as (
                select card_id, printing_code, observed_days, current_price,
                       case when days_7  >= :minDaysShort then ma7  end as ma7,
                       case when days_30 >= :minDaysMedium then ma30 end as ma30,
                       case when days_90 >= :minDaysLong then ma90 end as ma90,
                       -- A "recent high" needs a stretch of observations behind it.
                       -- Otherwise today's price is trivially its own peak and the
                       -- discount component reports a confident 0% off.
                       case when days_90 >= :minDaysLong then peak_90 end as peak_90,
                       case when observed_days >= :minDaysLong then peak_180 end as peak_180,
                       case when days_30 >= :minDaysMedium then raw_slope_30 end as raw_slope_30,
                       case when days_90 >= :minDaysLong then raw_slope_90 end as raw_slope_90,
                       case when days_90 >= :minDaysLong then sd_90 end as sd_90,
                       case when days_30 >= :minDaysMedium then value_30d_ago end as value_30d_ago
                from raw
            ),
            with_change as (
                select agg.*,
                       case when value_30d_ago is null or value_30d_ago = 0 then null
                            else (current_price - value_30d_ago) / value_30d_ago end as change_30
                from agg
            ),
            set_change as (
                -- Median, not mean: one mispriced chase card would otherwise define the
                -- whole set's move.
                select c.set_id,
                       percentile_cont(0.5) within group (order by w.change_30) as median_change_30
                from with_change w
                join card c on c.id = w.card_id
                where w.change_30 is not null
                group by c.set_id
            )
            select w.card_id, w.printing_code,
                   w.observed_days, w.peak_90, w.peak_180, w.ma7, w.ma30, w.ma90,
                   w.sd_90, w.current_price, w.change_30,
                   -- Slope as a fraction of the mean price per day, so a $500 card and a
                   -- $5 card moving at the same rate score the same.
                   case when w.ma90 is null or w.ma90 = 0 then null
                        else w.raw_slope_30 / w.ma90 end as slope_30,
                   case when w.ma90 is null or w.ma90 = 0 then null
                        else w.raw_slope_90 / w.ma90 end as slope_90,
                   case when w.ma90 is null or w.ma90 = 0 then null
                        else w.sd_90 / w.ma90 end as volatility,
                   case when cp.mid is null or cp.mid = 0 or cp.high is null or cp.low is null
                        then null else (cp.high - cp.low) / cp.mid end as spread_ratio,
                   sc.median_change_30,
                   c.rarity,
                   pt.scarcity_weight,
                   cs.release_date,
                   cm.avg7  as cm_avg7,
                   cm.avg30 as cm_avg30
            from with_change w
            join card c        on c.id = w.card_id
            join card_set cs   on cs.id = c.set_id
            join printing_type pt on pt.code = w.printing_code
            left join card_price cp
                   on cp.card_id = w.card_id and cp.printing_code = w.printing_code
                  and cp.source_code = :source
            left join set_change sc on sc.set_id = c.set_id
            -- Cardmarket's rolling averages for the same card: its own printing if it has
            -- one, otherwise the card's default block. This is what lets the momentum
            -- component say anything before we have our own history.
            left join lateral (
                select p.avg7, p.avg30
                from card_price p
                where p.card_id = w.card_id
                  and p.source_code = 'cardmarket'
                order by (p.printing_code = w.printing_code) desc,
                         (p.printing_code = 'normal') desc
                limit 1
            ) cm on true
            """;

    @Transactional
    public int recompute() {
        Map<String, BigDecimal> weights = loadWeights();
        if (weights.isEmpty()) {
            log.warn("No enabled signal weights; skipping metrics recompute");
            return 0;
        }

        List<CardSignalInput> inputs = jdbc.query(AGGREGATE_SQL,
                new MapSqlParameterSource()
                        .addValue("source", VALUATION_SOURCE)
                        .addValue("minDaysShort", MIN_DAYS_SHORT)
                        .addValue("minDaysMedium", MIN_DAYS_MEDIUM)
                        .addValue("minDaysLong", MIN_DAYS_LONG),
                (rs, i) -> new CardSignalInput(
                        rs.getString("card_id"),
                        rs.getString("printing_code"),
                        VALUATION_SOURCE,
                        rs.getBigDecimal("current_price"),
                        rs.getBigDecimal("peak_90"),
                        rs.getBigDecimal("peak_180"),
                        rs.getBigDecimal("ma7"),
                        rs.getBigDecimal("ma30"),
                        rs.getBigDecimal("ma90"),
                        rs.getBigDecimal("slope_30"),
                        rs.getBigDecimal("slope_90"),
                        rs.getBigDecimal("volatility"),
                        rs.getBigDecimal("spread_ratio"),
                        rs.getBigDecimal("cm_avg7"),
                        rs.getBigDecimal("cm_avg30"),
                        rs.getBigDecimal("median_change_30"),
                        rs.getBigDecimal("change_30"),
                        rs.getString("rarity"),
                        rs.getBigDecimal("scarcity_weight"),
                        toLocalDate(rs.getDate("release_date")),
                        rs.getInt("observed_days")));

        LocalDate today = LocalDate.now();
        List<Object[]> rows = new ArrayList<>(inputs.size());
        for (CardSignalInput input : inputs) {
            SignalScorer.Result result = scorer.score(input, weights);
            rows.add(new Object[]{
                    input.cardId(), input.printingCode(), VALUATION_SOURCE, today,
                    input.currentPrice(), input.peak90(), input.peak180(),
                    input.ma7(), input.ma30(), input.ma90(),
                    input.slope30(), input.slope90(), input.volatility(), input.spreadRatio(),
                    input.observedDays(), result.composite(), result.confidence().name(),
                    BreakdownJson.serialise(result.breakdown())});
        }

        jdbc.getJdbcTemplate().batchUpdate("""
                insert into card_metrics (
                    card_id, printing_code, source_code, computed_on,
                    current_price, peak_90, peak_180, ma7, ma30, ma90,
                    slope_30, slope_90, volatility, spread_ratio,
                    observed_days, composite_score, confidence, components)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?::jsonb)
                on conflict (card_id, printing_code, source_code) do update set
                    computed_on = excluded.computed_on,
                    current_price = excluded.current_price,
                    peak_90 = excluded.peak_90,
                    peak_180 = excluded.peak_180,
                    ma7 = excluded.ma7,
                    ma30 = excluded.ma30,
                    ma90 = excluded.ma90,
                    slope_30 = excluded.slope_30,
                    slope_90 = excluded.slope_90,
                    volatility = excluded.volatility,
                    spread_ratio = excluded.spread_ratio,
                    observed_days = excluded.observed_days,
                    composite_score = excluded.composite_score,
                    confidence = excluded.confidence,
                    components = excluded.components
                """, rows);

        log.info("Recomputed metrics for {} card printings", rows.size());
        return rows.size();
    }

    private Map<String, BigDecimal> loadWeights() {
        Map<String, BigDecimal> weights = new HashMap<>();
        jdbc.query("select code, weight from signal_weight where enabled", Map.of(), rs -> {
            weights.put(rs.getString("code"), rs.getBigDecimal("weight"));
        });
        return weights;
    }

    private static LocalDate toLocalDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
