/** Mirrors com.pokedex.collection.api.CollectionDtos exactly. */

export interface HoldingRequest {
  cardId: string
  printingCode: string
  conditionCode: string
  quantity: number
  /** null means "no purchase price recorded" — never send 0 for that. */
  acquiredPrice: number | null
  acquiredDate: string | null
  notes: string | null
}

export interface HoldingDto {
  id: number
  cardId: string
  cardName: string
  cardNumber: string | null
  setName: string
  imageSmall: string | null
  printingCode: string
  printingLabel: string
  conditionCode: string
  conditionLabel: string
  conditionAbbreviation: string
  quantity: number
  acquiredPrice: number | null
  acquiredDate: string | null
  notes: string | null
  /** Per-copy Near Mint price, before the condition multiplier. */
  unitMarketPrice: number | null
  /** Per-copy price after the condition multiplier. */
  adjustedUnitPrice: number | null
  /** null when the card has no price for that printing — not zero. */
  marketValue: number | null
  costBasis: number | null
  gainLoss: number | null
  gainLossPercent: number | null
}

export interface PortfolioSummaryDto {
  totalMarketValue: number
  totalCostBasis: number
  /**
   * Covers only holdings that have BOTH a cost basis and a market price. Pairing this
   * with totalMarketValue would overstate gains, which is why comparableMarketValue
   * exists alongside it.
   */
  unrealizedGainLoss: number
  unrealizedGainLossPercent: number | null
  comparableMarketValue: number
  totalCopies: number
  distinctCards: number
  holdingCount: number
  holdingsWithoutCost: number
  unpricedHoldings: number
}

export interface CollectionViewDto {
  summary: PortfolioSummaryDto
  holdings: HoldingDto[]
}

export interface CardConditionDto {
  code: string
  label: string
  abbreviation: string
  valueMultiplier: number
  isDefault: boolean
}
