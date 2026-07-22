import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import type {
  CardConditionDto,
  CollectionViewDto,
  HoldingDto,
  HoldingRequest,
} from './types/collection'

export function useCollection() {
  return useQuery({
    queryKey: ['collection'],
    queryFn: () => api.get<CollectionViewDto>('/api/collection'),
  })
}

export function useConditions() {
  return useQuery({
    queryKey: ['conditions'],
    queryFn: () => api.get<CardConditionDto[]>('/api/lookups/conditions'),
    staleTime: 60 * 60 * 1000,
  })
}

/** Any mutation changes portfolio totals, so the whole view is refetched. */
function useCollectionMutation<TArgs>(fn: (args: TArgs) => Promise<unknown>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['collection'] }),
  })
}

export function useAddHolding() {
  return useCollectionMutation((request: HoldingRequest) =>
    api.post<HoldingDto>('/api/collection/holdings', request),
  )
}

export function useUpdateHolding() {
  return useCollectionMutation(({ id, request }: { id: number; request: HoldingRequest }) =>
    api.put<HoldingDto>(`/api/collection/holdings/${id}`, request),
  )
}

export function useDeleteHolding() {
  return useCollectionMutation((id: number) => api.delete<void>(`/api/collection/holdings/${id}`))
}
