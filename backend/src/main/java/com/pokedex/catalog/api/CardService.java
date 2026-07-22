package com.pokedex.catalog.api;

import com.pokedex.catalog.Card;
import com.pokedex.catalog.CardPrice;
import com.pokedex.catalog.CardPriceRepository;
import com.pokedex.catalog.CardRepository;
import com.pokedex.catalog.CardSetRepository;
import com.pokedex.catalog.api.CardDtos.CardDetailDto;
import com.pokedex.catalog.api.CardDtos.CardSetDto;
import com.pokedex.catalog.api.CardDtos.CardSummaryDto;
import com.pokedex.catalog.api.CardDtos.PageDto;
import com.pokedex.core.error.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CardService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CardRepository cards;
    private final CardSetRepository sets;
    private final CardPriceRepository prices;
    private final CardMapper mapper;

    public CardService(CardRepository cards, CardSetRepository sets,
                       CardPriceRepository prices, CardMapper mapper) {
        this.cards = cards;
        this.sets = sets;
        this.prices = prices;
        this.mapper = mapper;
    }

    public PageDto<CardSummaryDto> search(String name, String setId, int page, int pageSize) {
        int size = Math.clamp(pageSize, 1, MAX_PAGE_SIZE);
        Page<Card> results = cards.search(
                namePattern(name), blankToEmpty(setId),
                // Secondary sort on id keeps paging stable: name alone is far from
                // unique, and equal-name rows could otherwise shuffle between pages.
                PageRequest.of(Math.max(page, 0), size, Sort.by("name").ascending().and(Sort.by("id"))));

        // One price query for the whole page rather than one per card.
        Map<String, List<CardPrice>> pricesByCard = pricesFor(results.getContent().stream().map(Card::getId).toList());

        List<CardSummaryDto> items = results.getContent().stream()
                .map(card -> mapper.toSummary(card, pricesByCard.getOrDefault(card.getId(), List.of())))
                .toList();

        return new PageDto<>(items, results.getNumber(), results.getSize(),
                results.getTotalElements(), results.getTotalPages());
    }

    public CardDetailDto get(String id) {
        Card card = cards.findByIdWithSet(id).orElseThrow(() -> NotFoundException.card(id));
        return mapper.toDetail(card, prices.findByCardId(id));
    }

    public List<CardSetDto> listSets() {
        return sets.findAllByOrderByReleaseDateDesc().stream().map(mapper::toDto).toList();
    }

    private Map<String, List<CardPrice>> pricesFor(List<String> cardIds) {
        if (cardIds.isEmpty()) {
            return Map.of();
        }
        return prices.findByCardIdIn(cardIds).stream()
                .collect(Collectors.groupingBy(p -> p.getCard().getId()));
    }

    private static String blankToEmpty(String value) {
        return value == null || value.isBlank() ? "" : value.trim();
    }

    /**
     * Builds the LIKE pattern the repository expects: lowercased and %-wrapped, or an
     * empty string meaning "no name filter". Escapes the SQL wildcards first so a
     * search for "Farfetch'd %" cannot turn into a match-everything query.
     */
    private static String namePattern(String name) {
        String trimmed = blankToEmpty(name);
        if (trimmed.isEmpty()) {
            return "";
        }
        String escaped = trimmed.toLowerCase()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
