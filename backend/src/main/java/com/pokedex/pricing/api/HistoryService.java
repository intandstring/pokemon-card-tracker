package com.pokedex.pricing.api;

import com.pokedex.catalog.CardRepository;
import com.pokedex.core.error.NotFoundException;
import com.pokedex.pricing.api.HistoryDtos.CardHistoryDto;
import com.pokedex.pricing.api.HistoryDtos.PortfolioHistoryDto;
import com.pokedex.pricing.api.HistoryDtos.PortfolioPointDto;
import com.pokedex.pricing.api.HistoryDtos.PricePointDto;
import com.pokedex.pricing.api.HistoryDtos.PriceSeriesDto;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class HistoryService {

    /** Five years. Generous, but bounded so one request cannot ask for everything. */
    private static final int MAX_DAYS = 1825;

    private final NamedParameterJdbcTemplate jdbc;
    private final CardRepository cards;

    public HistoryService(NamedParameterJdbcTemplate jdbc, CardRepository cards) {
        this.jdbc = jdbc;
        this.cards = cards;
    }

    /** Flat row as the query returns it, before grouping into per-printing series. */
    private record Row(LocalDate capturedOn, String printingCode, String printingLabel,
                       String sourceCode, String currency,
                       BigDecimal value, BigDecimal low, BigDecimal high) {
    }

    public CardHistoryDto cardHistory(String cardId, String sourceCode, int days) {
        if (!cards.existsById(cardId)) {
            throw NotFoundException.card(cardId);
        }
        LocalDate from = LocalDate.now().minusDays(Math.clamp(days, 1, MAX_DAYS));

        List<Row> rows = jdbc.query("""
                select ps.captured_on, ps.printing_code, pt.label as printing_label,
                       ps.source_code, src.currency,
                       coalesce(ps.market, ps.mid, ps.trend) as value,
                       ps.low, ps.high
                from price_snapshot ps
                join printing_type pt on pt.code = ps.printing_code
                join price_source src on src.code = ps.source_code
                where ps.card_id = :cardId
                  and ps.source_code = :sourceCode
                  and ps.captured_on >= :from
                order by ps.printing_code, ps.captured_on
                """,
                new MapSqlParameterSource()
                        .addValue("cardId", cardId)
                        .addValue("sourceCode", sourceCode)
                        .addValue("from", from),
                (rs, i) -> new Row(
                        rs.getDate("captured_on").toLocalDate(),
                        rs.getString("printing_code"),
                        rs.getString("printing_label"),
                        rs.getString("source_code"),
                        rs.getString("currency"),
                        rs.getBigDecimal("value"),
                        rs.getBigDecimal("low"),
                        rs.getBigDecimal("high")));

        // Printings are charted as separate lines: a 1st-edition holo and its unlimited
        // reprint are different markets and averaging them would describe neither.
        // LinkedHashMap keeps the query's ordering, so points stay chronological.
        Map<String, List<Row>> byPrinting = new LinkedHashMap<>();
        for (Row row : rows) {
            byPrinting.computeIfAbsent(row.printingCode(), k -> new java.util.ArrayList<>()).add(row);
        }

        List<PriceSeriesDto> series = byPrinting.values().stream()
                .map(group -> {
                    Row first = group.getFirst();
                    return new PriceSeriesDto(first.printingCode(), first.printingLabel(),
                            first.sourceCode(), first.currency(),
                            group.stream()
                                    .map(r -> new PricePointDto(r.capturedOn(), r.value(), r.low(), r.high()))
                                    .toList());
                })
                .toList();

        // Distinct capture dates, not row count: several printings share a day, and
        // "we have 3 days of data" is what the confidence messaging needs to say.
        List<LocalDate> distinctDays = rows.stream().map(Row::capturedOn).distinct().sorted().toList();

        return new CardHistoryDto(cardId, distinctDays.size(),
                distinctDays.isEmpty() ? null : distinctDays.getFirst(),
                distinctDays.isEmpty() ? null : distinctDays.getLast(),
                series);
    }

    public PortfolioHistoryDto portfolioHistory(int days) {
        LocalDate from = LocalDate.now().minusDays(Math.clamp(days, 1, MAX_DAYS));

        List<PortfolioPointDto> points = jdbc.query("""
                select captured_on, market_value, cost_basis, comparable_market_value,
                       total_copies, holding_count
                from portfolio_snapshot
                where captured_on >= :from
                order by captured_on
                """,
                new MapSqlParameterSource().addValue("from", from),
                (rs, i) -> {
                    BigDecimal comparable = rs.getBigDecimal("comparable_market_value");
                    BigDecimal cost = rs.getBigDecimal("cost_basis");
                    return new PortfolioPointDto(
                            rs.getDate("captured_on").toLocalDate(),
                            rs.getBigDecimal("market_value"),
                            cost,
                            comparable,
                            // The same comparable-only rule as the live summary, so the
                            // chart and the header can never disagree about gain.
                            comparable.subtract(cost),
                            rs.getInt("total_copies"),
                            rs.getInt("holding_count"));
                });

        return new PortfolioHistoryDto(points.size(), points);
    }
}
