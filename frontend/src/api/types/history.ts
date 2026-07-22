/** Mirrors com.pokedex.pricing.api.HistoryDtos exactly. */

export interface PricePointDto {
  capturedOn: string
  value: number | null
  low: number | null
  high: number | null
}

export interface PriceSeriesDto {
  printingCode: string
  printingLabel: string
  sourceCode: string
  currency: string
  points: PricePointDto[]
}

export interface CardHistoryDto {
  cardId: string
  /** Distinct capture dates. Drives the confidence messaging, not decoration. */
  observedDays: number
  firstObserved: string | null
  lastObserved: string | null
  series: PriceSeriesDto[]
}

export interface PortfolioPointDto {
  capturedOn: string
  marketValue: number
  costBasis: number
  comparableMarketValue: number
  /** comparableMarketValue - costBasis, matching the live summary's rule. */
  gainLoss: number
  totalCopies: number
  holdingCount: number
}

export interface PortfolioHistoryDto {
  observedDays: number
  points: PortfolioPointDto[]
}
