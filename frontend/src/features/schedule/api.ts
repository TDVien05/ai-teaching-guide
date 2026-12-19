import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { GoogleStatus, ScheduleItem } from '../../lib/api/types';

/** Under the teacher's classes key, so deleting a class also drops its schedule. */
const scheduleKey = (classId: string) => ['teacher', 'classes', classId, 'schedule'] as const;
const googleKey = ['teacher', 'google'] as const;

export type ScheduleInput = {
  weekday: number;
  startTime: string;
  endTime: string;
  startsOn: string;
  endsOn: string;
  room?: string;
  note?: string;
};

export function useSchedule(classId: string) {
  return useQuery({ queryKey: scheduleKey(classId), queryFn: () => api<ScheduleItem[]>(`/teacher/classes/${classId}/schedule`) });
}

export function useAddSession(classId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: ScheduleInput) => api<ScheduleItem>(`/teacher/classes/${classId}/schedule`, { method: 'POST', body: input }),
    onSuccess: () => qc.invalidateQueries({ queryKey: scheduleKey(classId) }),
  });
}

export function useUpdateSession(classId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, ...input }: ScheduleInput & { id: string }) => api<ScheduleItem>(`/teacher/classes/${classId}/schedule/${id}`, { method: 'PUT', body: input }),
    onSuccess: () => qc.invalidateQueries({ queryKey: scheduleKey(classId) }),
  });
}

export function useDeleteSession(classId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => api<void>(`/teacher/classes/${classId}/schedule/${id}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: scheduleKey(classId) }),
  });
}

export function useGoogleStatus() {
  return useQuery({ queryKey: googleKey, queryFn: () => api<GoogleStatus>('/teacher/google/status') });
}

/** Asks the server for Google's consent URL, then leaves the app for it (a fetch cannot follow that page). */
export function useConnectGoogle() {
  return useMutation({
    mutationFn: () => api<{ url: string }>('/teacher/google/connect'),
    onSuccess: ({ url }) => window.location.assign(url),
  });
}

export function useUnlinkGoogle() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => api<void>('/teacher/google', { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: googleKey }),
  });
}

/** Creates the Google events that are missing; `failed` is how many sessions are still not synced. */
export function useSyncSchedule() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => api<{ failed: number }>('/teacher/schedule/sync', { method: 'POST' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['teacher', 'classes'] }),
  });
}
