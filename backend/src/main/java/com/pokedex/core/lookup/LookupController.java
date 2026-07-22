package com.pokedex.core.lookup;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * Exposes the lookup tables so the frontend never hardcodes a closed value set.
 * Adding a printing variant or price source is an INSERT, not a code change.
 */
@RestController
@RequestMapping("/api/lookups")
public class LookupController {

    private final PrintingTypeRepository printingTypes;
    private final PriceSourceRepository priceSources;

    public LookupController(PrintingTypeRepository printingTypes, PriceSourceRepository priceSources) {
        this.printingTypes = printingTypes;
        this.priceSources = priceSources;
    }

    public record PrintingTypeDto(String code, String label, int sortOrder, BigDecimal scarcityWeight) {
    }

    public record PriceSourceDto(String code, String label, String currency, boolean perPrinting) {
    }

    @GetMapping("/printing-types")
    public List<PrintingTypeDto> printingTypes() {
        return printingTypes.findAllByOrderBySortOrderAscLabelAsc().stream()
                .map(p -> new PrintingTypeDto(p.getCode(), p.getLabel(), p.getSortOrder(), p.getScarcityWeight()))
                .toList();
    }

    @GetMapping("/price-sources")
    public List<PriceSourceDto> priceSources() {
        return priceSources.findAllByOrderBySortOrderAsc().stream()
                .map(s -> new PriceSourceDto(s.getCode(), s.getLabel(), s.getCurrency(), s.isPerPrinting()))
                .toList();
    }
}
