import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import type { CardHistoryDto, PortfolioHistoryDto } from './types/history'

export function useCardHistory(cardId: string | undefined, days = 90, source = 'tcgplayer') {
  return useQuery({
    queryKey: ['card-history', cardId, days, source],
    queryFn: () =>
      api.get<CardHistoryDto>(`/api/cards/${cardId}/history?days=${days}&source=${source}`),
    enabled: Boolean(cardId),
  })
}

export function usePortfolioHistory(days = 90) {
  return useQuery({
    queryKey: ['portfolio-history', days],
    queryFn: () => api.get<PortfolioHistoryDto>(`/api/portfolio/history?days=${days}`),
  })
}

/**
 * Runs tonight's capture now. The job refreshes prices upstream first, so this takes
 * minutes — the UI should say so rather than implying it is instant.
 */
export function useCaptureSnapshot() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<{ pricesCaptured: number }>('/api/portfolio/snapshot'),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['portfolio-history'] })
      queryClient.invalidateQueries({ queryKey: ['card-history'] })
    },
  })
}
