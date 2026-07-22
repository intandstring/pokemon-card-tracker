package com.pokedex.signals.api;

import com.pokedex.signals.BreakdownJson;
import com.pokedex.signals.ComponentScore;
import com.pokedex.signals.api.SignalDtos.ComponentBreakdownDto;
import com.pokedex.signals.api.SignalDtos.OpportunityDto;
import com.pokedex.signals.api.SignalDtos.OpportunityPageDto;
import com.pokedex.signals.api.SignalDtos.SignalWeightDto;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class OpportunityService {

    private static final int MAX_PAGE_SIZE = 60;

    /**
     * Confidence levels below this are hidden by default. A score built from almost
     * nothing is not a finding, and putting it on the board next to a well-evidenced one
     * would be the single most misleading thing this feature could do.
     */
    private static final List<String> DEFAULT_CONFIDENCE = List.of("LOW", "MODERATE", "GOOD");

    private final NamedParameterJdbcTemplate jdbc;

    public OpportunityService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<SignalWeightDto> weights() {
        return jdbc.query("""
                select code, label, weight, enabled, description
                from signal_weight order by sort_order
                """, Map.of(),
                (rs, i) -> new SignalWeightDto(rs.getString("code"), rs.getString("label"),
                        rs.getBigDecimal("weight"), rs.getBoolean("enabled"), rs.getString("description")));
    }

    public OpportunityPageDto opportunities(BigDecimal maxPrice,
                                            BigDecimal minPrice,
                                            String setId,
                                            List<String> confidence,
                                            boolean includeOwned,
                                            int page,
                                            int pageSize) {
        int size = Math.clamp(pageSize, 1, MAX_PAGE_SIZE);
        int offset = Math.max(page, 0) * size;
        List<String> levels = confidence == null || confidence.isEmpty() ? DEFAULT_CONFIDENCE : confidence;

        var params = new MapSqlParameterSource()
                .addValue("maxPrice", maxPrice)
                .addValue("minPrice", minPrice)
                .addValue("setId", setId == null || setId.isBlank() ? null : setId)
                .addValue("levels", levels)
                .addValue("includeOwned", includeOwned)
                .addValue("limit", size)
                .addValue("offset", offset);

        // Every optional filter is cast explicitly. Postgres cannot infer a type for a
        // bare null bind parameter, so `:setId is null` fails outright with "could not
        // determine data type of parameter" the moment a filter is left off — which is
        // the default request. Same trap the card search hit with lower(:name).
        String where = """
                where m.composite_score is not null
                  and m.confidence in (:levels)
                  and (cast(:maxPrice as numeric) is null or m.current_price <= cast(:maxPrice as numeric))
                  and (cast(:minPrice as numeric) is null or m.current_price >= cast(:minPrice as numeric))
                  and (cast(:setId as text) is null or c.set_id = cast(:setId as text))
                  and (cast(:includeOwned as boolean) = true or not exists (
                        select 1 from holding h
                        where h.card_id = m.card_id and h.printing_code = m.printing_code))
                """;

        Long total = jdbc.queryForObject("""
                select count(*) from card_metrics m
                join card c on c.id = m.card_id
                """ + where, params, Long.class);

        List<OpportunityDto> items = jdbc.query("""
                select m.card_id, m.printing_code, m.current_price, m.peak_180,
                       m.composite_score, m.confidence, m.observed_days, m.components,
                       c.name as card_name, c.number as card_number, c.rarity, c.image_small,
                       cs.id as set_id, cs.name as set_name, cs.release_date,
                       pt.label as printing_label,
                       exists (select 1 from holding h
                               where h.card_id = m.card_id and h.printing_code = m.printing_code) as owned,
                       exists (select 1 from watchlist_item w
                               where w.card_id = m.card_id and w.printing_code = m.printing_code) as watched
                from card_metrics m
                join card c on c.id = m.card_id
                join card_set cs on cs.id = c.set_id
                join printing_type pt on pt.code = m.printing_code
                """ + where + """
                order by m.composite_score desc, m.card_id
                limit :limit offset :offset
                """, params, (rs, i) -> {
            Map<String, ComponentScore> breakdown = BreakdownJson.deserialise(rs.getString("components"));
            return new OpportunityDto(
                    rs.getString("card_id"), rs.getString("card_name"), rs.getString("card_number"),
                    rs.getString("set_id"), rs.getString("set_name"), toLocalDate(rs.getDate("release_date")),
                    rs.getString("rarity"), rs.getString("image_small"),
                    rs.getString("printing_code"), rs.getString("printing_label"),
                    rs.getBigDecimal("current_price"), rs.getBigDecimal("peak_180"),
                    rs.getBigDecimal("composite_score"), rs.getString("confidence"),
                    rs.getInt("observed_days"), rs.getBoolean("owned"), rs.getBoolean("watched"),
                    summarise(breakdown), toBreakdownDtos(breakdown));
        });

        LocalDate computedOn = jdbc.queryForObject(
                "select max(computed_on) from card_metrics", Map.of(), LocalDate.class);
        Integer scored = jdbc.queryForObject(
                "select count(*) from card_metrics where composite_score is not null", Map.of(), Integer.class);

        long totalItems = total == null ? 0 : total;
        int totalPages = (int) Math.ceil(totalItems / (double) size);
        return new OpportunityPageDto(items, Math.max(page, 0), size, totalItems, totalPages,
                computedOn, scored == null ? 0 : scored);
    }

    /** Weight and label per component, so the UI can show what each contributed. */
    private Map<String, SignalWeightDto> weightIndex() {
        Map<String, SignalWeightDto> index = new LinkedHashMap<>();
        for (SignalWeightDto w : weights()) {
            index.put(w.code(), w);
        }
        return index;
    }

    private List<ComponentBreakdownDto> toBreakdownDtos(Map<String, ComponentScore> breakdown) {
        Map<String, SignalWeightDto> weights = weightIndex();
        List<ComponentBreakdownDto> out = new ArrayList<>();
        for (var entry : weights.entrySet()) {
            ComponentScore score = breakdown.get(entry.getKey());
            if (score == null) {
                continue;
            }
            out.add(new ComponentBreakdownDto(entry.getKey(), entry.getValue().label(),
                    entry.getValue().weight(), score.value(), score.explanation()));
        }
        return out;
    }

    /**
     * The plain-English line under each card.
     *
     * <p>Built only from components that actually fired, and it describes rather than
     * recommends — no card is ever called a buy. The board is titled "Worth a look" for
     * the same reason.
     */
    private String summarise(Map<String, ComponentScore> breakdown) {
        List<String> parts = new ArrayList<>();
        for (String code : List.of("discount_from_peak", "momentum", "relative_strength",
                "supply_cycle", "liquidity")) {
            ComponentScore score = breakdown.get(code);
            if (score != null && score.isComputable()) {
                parts.add(score.explanation());
            }
        }
        return parts.isEmpty() ? "Not enough evidence to describe yet." : String.join(". ", parts) + ".";
    }

    private static LocalDate toLocalDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
