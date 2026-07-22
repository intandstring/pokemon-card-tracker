import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import type {
  Confidence,
  OpportunityPageDto,
  SignalWeightDto,
  WatchlistItemDto,
  WatchlistRequest,
} from './types/signals'

export interface OpportunityFilters {
  maxPrice?: number | null
  minPrice?: number | null
  setId?: string
  confidence?: Confidence[]
  includeOwned?: boolean
  page?: number
  pageSize?: number
}

export function useOpportunities(filters: OpportunityFilters) {
  const query = new URLSearchParams()
  if (filters.maxPrice != null) query.set('maxPrice', String(filters.maxPrice))
  if (filters.minPrice != null) query.set('minPrice', String(filters.minPrice))
  if (filters.setId) query.set('setId', filters.setId)
  for (const c of filters.confidence ?? []) query.append('confidence', c)
  if (filters.includeOwned) query.set('includeOwned', 'true')
  query.set('page', String(filters.page ?? 0))
  query.set('pageSize', String(filters.pageSize ?? 24))

  return useQuery({
    queryKey: ['opportunities', filters],
    queryFn: () => api.get<OpportunityPageDto>(`/api/signals/opportunities?${query}`),
    placeholderData: keepPreviousData,
  })
}

export function useSignalWeights() {
  return useQuery({
    queryKey: ['signal-weights'],
    queryFn: () => api.get<SignalWeightDto[]>('/api/signals/weights'),
    staleTime: 60 * 60 * 1000,
  })
}

export function useWatchlist() {
  return useQuery({
    queryKey: ['watchlist'],
    queryFn: () => api.get<WatchlistItemDto[]>('/api/watchlist'),
  })
}

function useWatchlistMutation<TArgs>(fn: (args: TArgs) => Promise<unknown>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['watchlist'] })
      // The board renders a "watched" flag per card, so it goes stale too.
      queryClient.invalidateQueries({ queryKey: ['opportunities'] })
    },
  })
}

export function useAddToWatchlist() {
  return useWatchlistMutation((request: WatchlistRequest) =>
    api.post<WatchlistItemDto>('/api/watchlist', request),
  )
}

export function useRemoveFromWatchlist() {
  return useWatchlistMutation((id: number) => api.delete<void>(`/api/watchlist/${id}`))
}
