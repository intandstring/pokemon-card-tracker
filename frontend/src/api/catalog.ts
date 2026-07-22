import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import type { CardDetailDto, CardSetDto, CardSummaryDto, PageDto, SyncStatus } from './types/catalog'

export interface CardSearchParams {
  name?: string
  setId?: string
  page?: number
  pageSize?: number
}

export function useCardSearch(params: CardSearchParams) {
  const query = new URLSearchParams()
  if (params.name) query.set('name', params.name)
  if (params.setId) query.set('setId', params.setId)
  query.set('page', String(params.page ?? 0))
  query.set('pageSize', String(params.pageSize ?? 24))

  return useQuery({
    queryKey: ['cards', params],
    queryFn: () => api.get<PageDto<CardSummaryDto>>(`/api/cards?${query}`),
    // Keeps the previous page on screen while the next one loads, so paging and
    // typing don't blank the grid on every keystroke.
    placeholderData: keepPreviousData,
  })
}

export function useCard(id: string | undefined) {
  return useQuery({
    queryKey: ['card', id],
    queryFn: () => api.get<CardDetailDto>(`/api/cards/${id}`),
    enabled: Boolean(id),
  })
}

export function useSets() {
  return useQuery({
    queryKey: ['sets'],
    queryFn: () => api.get<CardSetDto[]>('/api/sets'),
    // Sets change a handful of times a year.
    staleTime: 60 * 60 * 1000,
  })
}

export function useSyncStatus() {
  return useQuery({
    queryKey: ['catalog-sync'],
    queryFn: () => api.get<SyncStatus>('/api/catalog/sync'),
    // Poll every 2s while a sync is in flight; otherwise leave the server alone.
    refetchInterval: (query) => (query.state.data?.running ? 2000 : false),
  })
}

export function useStartSync() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<SyncStatus>('/api/catalog/sync'),
    onSuccess: (status) => {
      queryClient.setQueryData(['catalog-sync'], status)
      queryClient.invalidateQueries({ queryKey: ['cards'] })
      queryClient.invalidateQueries({ queryKey: ['sets'] })
    },
  })
}
