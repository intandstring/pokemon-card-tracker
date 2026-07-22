/** Mirrors com.pokedex.signals.api.SignalDtos exactly. */

export interface ComponentBreakdownDto {
  code: string
  label: string
  weight: number
  /** null means the component could not be computed — NOT that it scored zero. */
  score: number | null
  explanation: string
}

export interface OpportunityDto {
  cardId: string
  cardName: string
  cardNumber: string | null
  setId: string
  setName: string
  setReleaseDate: string | null
  rarity: string | null
  imageSmall: string | null
  printingCode: string
  printingLabel: string
  currentPrice: number | null
  peak180: number | null
  compositeScore: number | null
  confidence: Confidence
  observedDays: number
  owned: boolean
  watched: boolean
  summary: string
  components: ComponentBreakdownDto[]
}

export type Confidence = 'NONE' | 'VERY_LOW' | 'LOW' | 'MODERATE' | 'GOOD'

export interface OpportunityPageDto {
  items: OpportunityDto[]
  page: number
  pageSize: number
  totalItems: number
  totalPages: number
  computedOn: string | null
  scoredPrintings: number
}

export interface SignalWeightDto {
  code: string
  label: string
  weight: number
  enabled: boolean
  description: string | null
}

export interface WatchlistItemDto {
  id: number
  cardId: string
  cardName: string
  setName: string
  imageSmall: string | null
  printingCode: string
  printingLabel: string
  note: string | null
  targetPrice: number | null
  currentPrice: number | null
  compositeScore: number | null
  confidence: Confidence | null
  targetMet: boolean
}

export interface WatchlistRequest {
  cardId: string
  printingCode: string
  note: string | null
  targetPrice: number | null
}
