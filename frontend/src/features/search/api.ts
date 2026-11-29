import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { SearchResponse } from '../../lib/api/types';

/** Searches your own assignments and file content (keywords + semantic if embedding is configured). */
export function useSearch(query: string) {
  const q = query.trim();
  return useQuery({
    queryKey: ['search', q],
    queryFn: () => api<SearchResponse>(`/search?${new URLSearchParams({ q, limit: '10' })}`),
    enabled: q.length >= 2,
    placeholderData: keepPreviousData,
    staleTime: 30_000,
  });
}
