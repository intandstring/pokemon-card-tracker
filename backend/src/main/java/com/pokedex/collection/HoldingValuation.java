package com.pokedex.collection;

import com.pokedex.catalog.CardPrice;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The valuation of a single holding, and the one place the arithmetic lives.
 *
 * <p>Every figure is nullable in the same way the inputs are. A card with no listing
 * has an unknown value, not a zero one, and the distinction is preserved all the way
 * to the API so the UI can render "—" rather than "$0.00".
 */
public record HoldingValuation(
        BigDecimal unitMarketPrice,
        BigDecimal adjustedUnitPrice,
        BigDecimal marketValue,
        BigDecimal costBasis,
        BigDecimal gainLoss,
        BigDecimal gainLossPercent) {

    private static final int MONEY_SCALE = 2;
    private static final int PERCENT_SCALE = 2;

    /**
     * Values one holding against its Near Mint market price.
     *
     * @param price the TCGplayer row for this card and printing, or null if unpriced
     */
    public static HoldingValuation of(Holding holding, CardPrice price) {
        BigDecimal unitMarket = price == null ? null : price.valuationPrice();
        BigDecimal costBasis = holding.costBasis();

        if (unitMarket == null) {
            // Unpriced: cost basis is still known and worth reporting, but no gain can
            // be computed against a price that does not exist.
            return new HoldingValuation(null, null, null, costBasis, null, null);
        }

        // Upstream prices describe Near Mint copies, so the grade multiplier applies
        // here rather than anywhere the price is first read.
        BigDecimal adjustedUnit = unitMarket
                .multiply(holding.getCondition().getValueMultiplier())
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal marketValue = adjustedUnit
                .multiply(BigDecimal.valueOf(holding.getQuantity()))
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        if (costBasis == null) {
            return new HoldingValuation(unitMarket, adjustedUnit, marketValue, null, null, null);
        }

        BigDecimal gainLoss = marketValue.subtract(costBasis);
        // A free card that gained value has an undefined percentage, not an infinite
        // one; dividing here would throw.
        BigDecimal gainLossPercent = costBasis.signum() == 0
                ? null
                : gainLoss.multiply(BigDecimal.valueOf(100))
                        .divide(costBasis, PERCENT_SCALE, RoundingMode.HALF_UP);

        return new HoldingValuation(unitMarket, adjustedUnit, marketValue, costBasis, gainLoss, gainLossPercent);
    }

    public boolean isPriced() {
        return marketValue != null;
    }

    public boolean hasCostBasis() {
        return costBasis != null;
    }
}
