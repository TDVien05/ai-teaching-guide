import { useInfiniteQuery, useMutation, useQueryClient, type InfiniteData } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { ChatMessage, FeedbackCategory, Page } from '../../lib/api/types';

export const messageKeys = {
  step: (stepId: string) => ['messages', stepId] as const,
};

// Page 0 is the newest page. Older pages go first; a message that moved between two page requests shows once.
function selectMessages(data: InfiniteData<Page<ChatMessage>>): ChatMessage[] {
  const byId = new Map<string, ChatMessage>();
  for (const page of [...data.pages].reverse()) for (const m of page.items) byId.set(m.id, m);
  return [...byId.values()];
}

export function useStepMessages(stepId: string) {
  return useInfiniteQuery({
    queryKey: messageKeys.step(stepId),
    queryFn: ({ pageParam }) =>
      api<Page<ChatMessage>>(`/steps/${encodeURIComponent(stepId)}/messages?size=50&page=${pageParam}`),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    select: selectMessages,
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
