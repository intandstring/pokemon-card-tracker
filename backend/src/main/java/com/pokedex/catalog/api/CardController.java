package com.pokedex.catalog.api;

import com.pokedex.catalog.api.CardDtos.CardDetailDto;
import com.pokedex.catalog.api.CardDtos.CardSetDto;
import com.pokedex.catalog.api.CardDtos.CardSummaryDto;
import com.pokedex.catalog.api.CardDtos.PageDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class CardController {

    private final CardService service;

    public CardController(CardService service) {
        this.service = service;
    }

    @GetMapping("/api/cards")
    public PageDto<CardSummaryDto> search(@RequestParam(required = false) String name,
                                          @RequestParam(required = false) String setId,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "24") int pageSize) {
        return service.search(name, setId, page, pageSize);
    }

    @GetMapping("/api/cards/{id}")
    public CardDetailDto get(@PathVariable String id) {
        return service.get(id);
    }

    /** Sits at /api/sets, not /api/cards/sets, so it can never shadow a card id. */
    @GetMapping("/api/sets")
    public List<CardSetDto> sets() {
        return service.listSets();
    }
}
