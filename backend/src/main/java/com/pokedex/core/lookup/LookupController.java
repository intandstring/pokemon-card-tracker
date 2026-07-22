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
    private final CardConditionRepository conditions;

    public LookupController(PrintingTypeRepository printingTypes,
                            PriceSourceRepository priceSources,
                            CardConditionRepository conditions) {
        this.printingTypes = printingTypes;
        this.priceSources = priceSources;
        this.conditions = conditions;
    }

    public record PrintingTypeDto(String code, String label, int sortOrder, BigDecimal scarcityWeight) {
    }

    public record PriceSourceDto(String code, String label, String currency, boolean perPrinting) {
    }

    public record CardConditionDto(String code, String label, String abbreviation,
                                   BigDecimal valueMultiplier, boolean isDefault) {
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

    @GetMapping("/conditions")
    public List<CardConditionDto> conditions() {
        return conditions.findAllByOrderBySortOrderAsc().stream()
                .map(c -> new CardConditionDto(c.getCode(), c.getLabel(), c.getAbbreviation(),
                        c.getValueMultiplier(), c.isDefault()))
                .toList();
    }
}
