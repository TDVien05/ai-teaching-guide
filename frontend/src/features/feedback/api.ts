import { useMutation, useQuery } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { StaffFeedback } from '../../lib/api/types';

/** A teacher's feedback about the system. */
export function useSendSystemFeedback() {
  return useMutation({
    mutationFn: (input: { category: StaffFeedback['category']; comment: string }) =>
      api<{ id: string; message: string }>('/teacher/feedback', { method: 'POST', body: input }),
  });
}

/** Admin: feedback sent by teachers, newest first. */
export function useTeacherFeedback() {
  return useQuery({ queryKey: ['admin', 'feedback'], queryFn: () => api<StaffFeedback[]>('/admin/feedback') });
}
