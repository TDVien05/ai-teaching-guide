import { useQuery } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { Statistics, SystemStatus } from '../../lib/api/types';

export function useStatistics() {
  return useQuery({
    queryKey: ['statistics'],
    queryFn: () => api<Statistics>('/me/statistics'),
  });
}

export function useSystemStatus() {
  return useQuery({
    queryKey: ['system-status'],
    queryFn: () => api<SystemStatus>('/system/status'),
    staleTime: 5 * 60_000,
  });
}
