package com.pokedex.collection.api;

import com.pokedex.PostgresTestBase;
import com.pokedex.catalog.CardPriceRepository;
import com.pokedex.catalog.CardRepository;
import com.pokedex.catalog.CardSetRepository;
import com.pokedex.catalog.sync.CatalogPageWriter;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.CardPayload;
import com.pokedex.catalog.sync.dto.PokemonTcgResponses.SetPayload;
import com.pokedex.collection.HoldingRepository;
import com.pokedex.collection.api.CollectionDtos.HoldingRequest;
import com.pokedex.core.error.BadRequestException;
import com.pokedex.core.error.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Portfolio arithmetic. These assertions are all hand-computable on purpose: this is
 * the number the collector will trust, and a silent rounding or fallback mistake here
 * misreports what they own.
 */
class CollectionServiceTest extends PostgresTestBase {

    @Autowired
    CollectionService service;
    @Autowired
    CatalogPageWriter writer;
    @Autowired
    HoldingRepository holdings;
    @Autowired
    CardRepository cards;
    @Autowired
    CardSetRepository sets;
    @Autowired
    CardPriceRepository prices;

    @BeforeEach
    void seed() {
        writer.writeSets(List.of(new SetPayload("base1", "Base", "Base", 102, 102, "1999/01/09", null)));
        writer.writeCards(List.of(
                priced("base1-4", "Charizard", "holofoil", new BigDecimal("100.00")),
                priced("base1-58", "Pikachu", "normal", new BigDecimal("5.00")),
                unpriced("base1-99", "Obscure Common")));
    }

    private static CardPayload priced(String id, String name, String printing, BigDecimal market) {
        var tcg = new CardPayload.TcgPlayer("url", "2026/07/21", Map.of(
                printing, new CardPayload.TcgPlayer.PriceBlock(null, null, null, market, null)));
        return new CardPayload(id, name, "1", "Rare", "Pokémon", List.of(), "Artist", null,
                new SetPayload("base1", "Base", null, null, null, null, null), tcg, null);
    }

    private static CardPayload unpriced(String id, String name) {
        return new CardPayload(id, name, "99", "Common", "Pokémon", List.of(), "Artist", null,
                new SetPayload("base1", "Base", null, null, null, null, null), null, null);
    }

    private static HoldingRequest request(String cardId, String printing, String condition,
                                          int qty, String acquiredPrice) {
        return new HoldingRequest(cardId, printing, condition, qty,
                acquiredPrice == null ? null : new BigDecimal(acquiredPrice),
                LocalDate.of(2025, 1, 15), null);
    }

    @Test
    void nearMintHoldingIsWorthTheFullMarketPrice() {
        var dto = service.add(request("base1-4", "holofoil", "NEAR_MINT", 2, "60.00"));

        assertThat(dto.unitMarketPrice()).isEqualByComparingTo("100.00");
        assertThat(dto.adjustedUnitPrice()).isEqualByComparingTo("100.00");
        assertThat(dto.marketValue()).isEqualByComparingTo("200.00");   // 2 x 100
        assertThat(dto.costBasis()).isEqualByComparingTo("120.00");     // 2 x 60
        assertThat(dto.gainLoss()).isEqualByComparingTo("80.00");
        assertThat(dto.gainLossPercent()).isEqualByComparingTo("66.67");
    }

    @Test
    void conditionMultiplierDiscountsThePrice() {
        // Moderately Played is 0.700: the same card, graded down, is genuinely less money.
        var dto = service.add(request("base1-4", "holofoil", "MODERATELY_PLAYED", 3, "50.00"));

        assertThat(dto.adjustedUnitPrice()).isEqualByComparingTo("70.00");
        assertThat(dto.marketValue()).isEqualByComparingTo("210.00");   // 3 x 70
        assertThat(dto.costBasis()).isEqualByComparingTo("150.00");
        assertThat(dto.gainLoss()).isEqualByComparingTo("60.00");
    }

    @Test
    void unpricedCardHasUnknownValueRatherThanZero() {
        var dto = service.add(request("base1-99", "normal", "NEAR_MINT", 1, "2.00"));

        assertThat(dto.marketValue()).isNull();
        assertThat(dto.gainLoss()).isNull();
        // The cost is still known and still worth showing.
        assertThat(dto.costBasis()).isEqualByComparingTo("2.00");
    }

    @Test
    void holdingWithNoPurchasePriceHasNoCostBasis() {
        // A pack pull. Recording zero here would report its whole value as profit.
        var dto = service.add(request("base1-4", "holofoil", "NEAR_MINT", 1, null));

        assertThat(dto.costBasis()).isNull();
        assertThat(dto.gainLoss()).isNull();
        assertThat(dto.marketValue()).isEqualByComparingTo("100.00");
    }

    @Test
    void gainIsMeasuredOnlyAgainstHoldingsThatHaveACostBasis() {
        // The trap this guards: $100 of pack pulls next to a $60 purchase now worth $100.
        // Naively, market ($200) minus cost ($60) reports a $140 gain on $60 spent.
        // Honestly, only the purchased card is comparable: $100 - $60 = $40.
        service.add(request("base1-4", "holofoil", "NEAR_MINT", 1, "60.00"));
        service.add(request("base1-4", "holofoil", "NEAR_MINT", 1, null));

        var summary = service.view().summary();

        assertThat(summary.totalMarketValue()).isEqualByComparingTo("200.00");
        assertThat(summary.totalCostBasis()).isEqualByComparingTo("60.00");
        assertThat(summary.comparableMarketValue()).isEqualByComparingTo("100.00");
        assertThat(summary.unrealizedGainLoss()).isEqualByComparingTo("40.00");
        assertThat(summary.unrealizedGainLossPercent()).isEqualByComparingTo("66.67");
        assertThat(summary.holdingsWithoutCost()).isEqualTo(1);
    }

    @Test
    void summaryCountsCopiesDistinctCardsAndGaps() {
        service.add(request("base1-4", "holofoil", "NEAR_MINT", 2, "60.00"));
        service.add(request("base1-4", "holofoil", "LIGHTLY_PLAYED", 1, "40.00"));
        service.add(request("base1-58", "normal", "NEAR_MINT", 10, "1.00"));
        service.add(request("base1-99", "normal", "NEAR_MINT", 1, "2.00"));

        var summary = service.view().summary();

        assertThat(summary.holdingCount()).isEqualTo(4);
        assertThat(summary.totalCopies()).isEqualTo(14);
        assertThat(summary.distinctCards()).isEqualTo(3);
        assertThat(summary.unpricedHoldings()).isEqualTo(1);
        // 2x100 + 1x85 (LP) + 10x5 + unpriced
        assertThat(summary.totalMarketValue()).isEqualByComparingTo("335.00");
    }

    @Test
    void separateLotsOfTheSameCardKeepTheirOwnPurchasePrices() {
        // Averaging these into one row would destroy the cost history.
        service.add(request("base1-4", "holofoil", "NEAR_MINT", 1, "20.00"));
        service.add(request("base1-4", "holofoil", "NEAR_MINT", 1, "150.00"));

        var view = service.view();

        assertThat(view.holdings()).hasSize(2);
        assertThat(view.holdings()).extracting("gainLoss")
                .containsExactlyInAnyOrder(new BigDecimal("80.00"), new BigDecimal("-50.00"));
        assertThat(view.summary().unrealizedGainLoss()).isEqualByComparingTo("30.00");
    }

    @Test
    void emptyCollectionSummarisesToZerosRatherThanFailing() {
        var summary = service.view().summary();

        assertThat(summary.totalMarketValue()).isEqualByComparingTo("0");
        assertThat(summary.holdingCount()).isZero();
        // No cost basis means no percentage exists to report.
        assertThat(summary.unrealizedGainLossPercent()).isNull();
    }

    @Test
    void updateChangesQuantityAndCondition() {
        var created = service.add(request("base1-4", "holofoil", "NEAR_MINT", 1, "60.00"));

        var updated = service.update(created.id(),
                request("base1-4", "holofoil", "HEAVILY_PLAYED", 2, "60.00"));

        assertThat(updated.quantity()).isEqualTo(2);
        assertThat(updated.adjustedUnitPrice()).isEqualByComparingTo("50.00");  // 0.500
        assertThat(updated.marketValue()).isEqualByComparingTo("100.00");
    }

    @Test
    void aHoldingCannotBeRepointedAtADifferentCard() {
        var created = service.add(request("base1-4", "holofoil", "NEAR_MINT", 1, "60.00"));

        assertThatThrownBy(() -> service.update(created.id(), request("base1-58", "normal", "NEAR_MINT", 1, "1.00")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void deleteRemovesTheHolding() {
        var created = service.add(request("base1-4", "holofoil", "NEAR_MINT", 1, "60.00"));

        service.delete(created.id());

        assertThat(service.view().holdings()).isEmpty();
    }

    @Test
    void unknownCardConditionOrPrintingIsRejected() {
        assertThatThrownBy(() -> service.add(request("nope-1", "holofoil", "NEAR_MINT", 1, "1.00")))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.add(request("base1-4", "notAPrinting", "NEAR_MINT", 1, "1.00")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.add(request("base1-4", "holofoil", "PRISTINE", 1, "1.00")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void aPrintingWithNoTcgplayerRowIsUnpricedRatherThanMisvalued() {
        // The card has a holofoil price but the collector owns the reverse holo. Falling
        // back to "some other printing's price" would quietly invent a valuation.
        var dto = service.add(request("base1-4", "reverseHolofoil", "NEAR_MINT", 1, "10.00"));

        assertThat(dto.marketValue()).isNull();
    }
}
