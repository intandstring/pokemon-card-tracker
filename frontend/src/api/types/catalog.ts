/**
 * Mirrors com.pokedex.catalog.api.CardDtos exactly. When a backend DTO changes, this
 * file changes in the same commit — the two are one contract.
 */

export interface CardSetDto {
  id: string
  name: string
  series: string | null
  total: number | null
  releaseDate: string | null
  logoUrl: string | null
  symbolUrl: string | null
}

export interface PriceDto {
  printingCode: string
  printingLabel: string
  sourceCode: string
  currency: string
  low: number | null
  mid: number | null
  high: number | null
  market: number | null
  trend: number | null
  avg1: number | null
  avg7: number | null
  avg30: number | null
  /** Server-resolved market/mid/trend fallback — never recompute this client-side. */
  valuation: number | null
  sourceUpdatedOn: string | null
}

export interface CardSummaryDto {
  id: string
  name: string
  number: string | null
  rarity: string | null
  imageSmall: string | null
  setId: string
  setName: string
  setReleaseDate: string | null
  topMarketPrice: number | null
  prices: PriceDto[]
}

export interface CardDetailDto {
  id: string
  name: string
  number: string | null
  rarity: string | null
  supertype: string | null
  subtypes: string[]
  artist: string | null
  imageSmall: string | null
  imageLarge: string | null
  set: CardSetDto
  prices: PriceDto[]
}

export interface PageDto<T> {
  items: T[]
  page: number
  pageSize: number
  totalItems: number
  totalPages: number
}

export interface SyncResult {
  setsSynced: number
  cardsSynced: number
  /** Pages upstream refused to serve. Above zero means re-running will fill gaps. */
  skippedPages: number
  tookSeconds: number
  totalSets: number
  totalCards: number
  finishedAt: string
}

export interface SyncStatus {
  running: boolean
  lastResult: SyncResult | null
  lastError: string | null
  totalSets: number
  totalCards: number
}
