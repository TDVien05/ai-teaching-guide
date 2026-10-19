import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { ChatMessage, FeedbackCategory, Page } from '../../lib/api/types';

export const messageKeys = {
  step: (stepId: string) => ['messages', stepId] as const,
};

export function useStepMessages(stepId: string) {
  return useQuery({
    queryKey: messageKeys.step(stepId),
    queryFn: () => api<Page<ChatMessage>>(`/steps/${encodeURIComponent(stepId)}/messages?size=50`),
  });
}

export function useSendMessage(stepId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { message: string; requestHint: boolean }) =>
      api<{ jobId: string }>(`/steps/${encodeURIComponent(stepId)}/messages`, { method: 'POST', body: input }),
    onSuccess: () => qc.invalidateQueries({ queryKey: messageKeys.step(stepId) }),
  });
}

export function useSendFeedback() {
  return useMutation({
    mutationFn: (input: { category: FeedbackCategory; assignmentId?: string; stepId?: string; comment?: string }) =>
      api<{ id: string; message: string }>('/feedback', { method: 'POST', body: input }),
  });
}

export function useSendGeneralMessage() {
  return useMutation({
    mutationFn: (input: { message: string; history: { role: 'STUDENT' | 'TUTOR'; content: string }[]; conversationId?: string }) =>
      api<{ jobId: string }>('/chat', { method: 'POST', body: input }),
  });
}
