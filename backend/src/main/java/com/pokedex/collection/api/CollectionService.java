package com.pokedex.collection.api;

import com.pokedex.catalog.Card;
import com.pokedex.catalog.CardPrice;
import com.pokedex.catalog.CardPriceRepository;
import com.pokedex.catalog.CardRepository;
import com.pokedex.collection.Holding;
import com.pokedex.collection.HoldingRepository;
import com.pokedex.collection.HoldingValuation;
import com.pokedex.collection.api.CollectionDtos.CollectionViewDto;
import com.pokedex.collection.api.CollectionDtos.HoldingDto;
import com.pokedex.collection.api.CollectionDtos.HoldingRequest;
import com.pokedex.collection.api.CollectionDtos.PortfolioSummaryDto;
import com.pokedex.core.error.BadRequestException;
import com.pokedex.core.error.NotFoundException;
import com.pokedex.core.lookup.CardCondition;
import com.pokedex.core.lookup.CardConditionRepository;
import com.pokedex.core.lookup.PriceSource;
import com.pokedex.core.lookup.PrintingType;
import com.pokedex.core.lookup.PrintingTypeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class CollectionService {

    private final HoldingRepository holdings;
    private final CardRepository cards;
    private final CardPriceRepository prices;
    private final PrintingTypeRepository printingTypes;
    private final CardConditionRepository conditions;

    public CollectionService(HoldingRepository holdings,
                             CardRepository cards,
                             CardPriceRepository prices,
                             PrintingTypeRepository printingTypes,
                             CardConditionRepository conditions) {
        this.holdings = holdings;
        this.cards = cards;
        this.prices = prices;
        this.printingTypes = printingTypes;
        this.conditions = conditions;
    }

    public CollectionViewDto view() {
        List<Holding> all = holdings.findAllForValuation();
        Map<String, CardPrice> priceIndex = tcgplayerPricesFor(all);

        List<HoldingDto> dtos = all.stream()
                .map(h -> toDto(h, HoldingValuation.of(h, priceIndex.get(priceKey(h)))))
                .toList();

        return new CollectionViewDto(summarise(all, priceIndex), dtos);
    }

    @Transactional
    public HoldingDto add(HoldingRequest request) {
        Card card = cards.findByIdWithSet(request.cardId())
                .orElseThrow(() -> NotFoundException.card(request.cardId()));
        Holding holding = new Holding(card, printing(request.printingCode()),
                condition(request.conditionCode()), request.quantity());
        apply(holding, request);
        return valueOne(holdings.save(holding));
    }

    @Transactional
    public HoldingDto update(long id, HoldingRequest request) {
        Holding holding = holdings.findById(id)
                .orElseThrow(() -> new NotFoundException("No holding with id " + id));
        // The card itself is not editable: changing it would turn one card's purchase
        // history into another's. Delete and re-add instead.
        if (!holding.getCard().getId().equals(request.cardId())) {
            throw new BadRequestException("A holding's card cannot be changed; delete it and add the other card");
        }
        holding.setPrinting(printing(request.printingCode()));
        holding.setCondition(condition(request.conditionCode()));
        holding.setQuantity(request.quantity());
        apply(holding, request);
        return valueOne(holdings.save(holding));
    }

    @Transactional
    public void delete(long id) {
        if (!holdings.existsById(id)) {
            throw new NotFoundException("No holding with id " + id);
        }
        holdings.deleteById(id);
    }

    private void apply(Holding holding, HoldingRequest request) {
        holding.setAcquiredPrice(request.acquiredPrice());
        holding.setAcquiredDate(request.acquiredDate());
        holding.setNotes(request.notes());
    }

    private HoldingDto valueOne(Holding holding) {
        CardPrice price = prices.findByCardId(holding.getCard().getId()).stream()
                .filter(p -> matchesTcgplayerPrinting(p, holding.getPrinting().getCode()))
                .findFirst()
                .orElse(null);
        return toDto(holding, HoldingValuation.of(holding, price));
    }

    /**
     * Indexes the TCGplayer price for every (card, printing) pair the collection uses,
     * in one query rather than one per holding.
     *
     * <p>TCGplayer only: it is the per-printing, USD source. Cardmarket rows are EUR and
     * priced per card, so mixing them in would silently add euros to a dollar total.
     */
    private Map<String, CardPrice> tcgplayerPricesFor(List<Holding> all) {
        if (all.isEmpty()) {
            return Map.of();
        }
        Set<String> cardIds = new HashSet<>();
        all.forEach(h -> cardIds.add(h.getCard().getId()));

        Map<String, CardPrice> index = new HashMap<>();
        for (CardPrice price : prices.findByCardIdIn(cardIds)) {
            if (PriceSource.TCGPLAYER.equals(price.getSourceCode().getCode())) {
                index.put(price.getCard().getId() + "|" + price.getPrintingCode().getCode(), price);
            }
        }
        return index;
    }

    private static String priceKey(Holding holding) {
        return holding.getCard().getId() + "|" + holding.getPrinting().getCode();
    }

    private static boolean matchesTcgplayerPrinting(CardPrice price, String printingCode) {
        return PriceSource.TCGPLAYER.equals(price.getSourceCode().getCode())
                && price.getPrintingCode().getCode().equals(printingCode);
    }

    private PortfolioSummaryDto summarise(List<Holding> all, Map<String, CardPrice> priceIndex) {
        BigDecimal totalMarket = BigDecimal.ZERO;
        BigDecimal totalCost = BigDecimal.ZERO;
        // Market value of only the holdings that also carry a cost basis. Comparing the
        // full market value against a partial cost basis would report every pack pull
        // as pure profit.
        BigDecimal comparableMarket = BigDecimal.ZERO;

        int copies = 0;
        int withoutCost = 0;
        int unpriced = 0;
        Set<String> distinct = new HashSet<>();

        for (Holding holding : all) {
            HoldingValuation valuation = HoldingValuation.of(holding, priceIndex.get(priceKey(holding)));
            copies += holding.getQuantity();
            distinct.add(holding.getCard().getId());

            if (valuation.isPriced()) {
                totalMarket = totalMarket.add(valuation.marketValue());
            } else {
                unpriced++;
            }

            if (valuation.hasCostBasis()) {
                totalCost = totalCost.add(valuation.costBasis());
                if (valuation.isPriced()) {
                    comparableMarket = comparableMarket.add(valuation.marketValue());
                }
            } else {
                withoutCost++;
            }
        }

        BigDecimal gain = comparableMarket.subtract(totalCost);
        BigDecimal gainPercent = totalCost.signum() == 0
                ? null
                : gain.multiply(BigDecimal.valueOf(100)).divide(totalCost, 2, RoundingMode.HALF_UP);

        return new PortfolioSummaryDto(totalMarket, totalCost, gain, gainPercent, comparableMarket,
                copies, distinct.size(), all.size(), withoutCost, unpriced);
    }

    private HoldingDto toDto(Holding h, HoldingValuation v) {
        Card card = h.getCard();
        return new HoldingDto(
                h.getId(), card.getId(), card.getName(), card.getNumber(), card.getSet().getName(),
                card.getImageSmall(),
                h.getPrinting().getCode(), h.getPrinting().getLabel(),
                h.getCondition().getCode(), h.getCondition().getLabel(), h.getCondition().getAbbreviation(),
                h.getQuantity(), h.getAcquiredPrice(), h.getAcquiredDate(), h.getNotes(),
                v.unitMarketPrice(), v.adjustedUnitPrice(), v.marketValue(),
                v.costBasis(), v.gainLoss(), v.gainLossPercent());
    }

    private PrintingType printing(String code) {
        return printingTypes.findById(code)
                .orElseThrow(() -> new BadRequestException("Unknown printing type: " + code));
    }

    private CardCondition condition(String code) {
        return conditions.findById(code)
                .orElseThrow(() -> new BadRequestException("Unknown condition: " + code));
    }
}
