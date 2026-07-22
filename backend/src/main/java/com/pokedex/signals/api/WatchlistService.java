package com.pokedex.signals.api;

import com.pokedex.core.error.BadRequestException;
import com.pokedex.core.error.NotFoundException;
import com.pokedex.signals.api.SignalDtos.WatchlistItemDto;
import com.pokedex.signals.api.SignalDtos.WatchlistRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class WatchlistService {

    private final NamedParameterJdbcTemplate jdbc;

    public WatchlistService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<WatchlistItemDto> list() {
        return jdbc.query("""
                select w.id, w.card_id, w.printing_code, w.note, w.target_price,
                       c.name as card_name, c.image_small,
                       cs.name as set_name,
                       pt.label as printing_label,
                       m.current_price, m.composite_score, m.confidence
                from watchlist_item w
                join card c on c.id = w.card_id
                join card_set cs on cs.id = c.set_id
                join printing_type pt on pt.code = w.printing_code
                left join card_metrics m
                       on m.card_id = w.card_id and m.printing_code = w.printing_code
                order by c.name, w.printing_code
                """, Map.of(), (rs, i) -> {
            BigDecimal target = rs.getBigDecimal("target_price");
            BigDecimal current = rs.getBigDecimal("current_price");
            return new WatchlistItemDto(
                    rs.getLong("id"), rs.getString("card_id"), rs.getString("card_name"),
                    rs.getString("set_name"), rs.getString("image_small"),
                    rs.getString("printing_code"), rs.getString("printing_label"),
                    rs.getString("note"), target, current,
                    rs.getBigDecimal("composite_score"), rs.getString("confidence"),
                    // Only true when both numbers exist — an unpriced card has not "met"
                    // anything, and saying it had would be a false alert.
                    target != null && current != null && current.compareTo(target) <= 0);
        });
    }

    @Transactional
    public WatchlistItemDto add(WatchlistRequest request) {
        requireCard(request.cardId());
        try {
            jdbc.update("""
                    insert into watchlist_item (card_id, printing_code, note, target_price)
                    values (:cardId, :printingCode, :note, :targetPrice)
                    """, new MapSqlParameterSource()
                    .addValue("cardId", request.cardId())
                    .addValue("printingCode", request.printingCode())
                    .addValue("note", request.note())
                    .addValue("targetPrice", request.targetPrice()));
        } catch (DuplicateKeyException e) {
            throw new BadRequestException("That card and printing is already on your watchlist");
        }
        return list().stream()
                .filter(w -> w.cardId().equals(request.cardId())
                        && w.printingCode().equals(request.printingCode()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Watchlist row vanished after insert"));
    }

    @Transactional
    public void remove(long id) {
        if (jdbc.update("delete from watchlist_item where id = :id",
                new MapSqlParameterSource().addValue("id", id)) == 0) {
            throw new NotFoundException("No watchlist item with id " + id);
        }
    }

    private void requireCard(String cardId) {
        Integer found = jdbc.queryForObject("select count(*) from card where id = :id",
                new MapSqlParameterSource().addValue("id", cardId), Integer.class);
        if (found == null || found == 0) {
            throw NotFoundException.card(cardId);
        }
    }
}
