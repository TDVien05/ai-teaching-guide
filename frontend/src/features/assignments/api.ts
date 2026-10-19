import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type {
  AssignmentDetail,
  AssignmentSummary,
  Attachment,
  Extraction,
  Grade,
  InputType,
  Page,
} from '../../lib/api/types';

export const assignmentKeys = {
  all: ['assignments'] as const,
  list: (subject: string | undefined, page: number) => ['assignments', 'list', subject ?? '', page] as const,
  detail: (id: string) => ['assignments', 'detail', id] as const,
  extraction: (id: string) => ['assignments', 'extraction', id] as const,
};

export interface CreateAssignmentInput {
  grade: Grade;
  subject?: string;
  title?: string;
  inputType: InputType;
  promptText: string;
}

export function useAssignments(subject: string | undefined, page: number) {
  const params = new URLSearchParams({ page: String(page), size: '20' });
  if (subject) params.set('subject', subject);
  return useQuery({
    queryKey: assignmentKeys.list(subject, page),
    queryFn: () => api<Page<AssignmentSummary>>(`/assignments?${params}`),
    placeholderData: keepPreviousData,
  });
}

export function useAssignment(id: string) {
  return useQuery({
    queryKey: assignmentKeys.detail(id),
    queryFn: () => api<AssignmentDetail>(`/assignments/${encodeURIComponent(id)}`),
  });
}

/** Tự hỏi lại mỗi 2 giây khi còn tệp đang được đọc (xử lý chạy nền ở backend). */
export function useExtraction(id: string) {
  return useQuery({
    queryKey: assignmentKeys.extraction(id),
    queryFn: () => api<Extraction>(`/assignments/${encodeURIComponent(id)}/extraction`),
    refetchInterval: (query) => (query.state.data?.processing ? 2000 : false),
  });
}

export function useUploadAttachment(assignmentId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append('file', file);
      return api<Attachment>(`/assignments/${encodeURIComponent(assignmentId)}/attachments`, {
        method: 'POST',
        body: form,
      });
    },
    onSettled: () => qc.invalidateQueries({ queryKey: assignmentKeys.extraction(assignmentId) }),
  });
}

export function useDeleteAttachment(assignmentId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (attachmentId: string) =>
      api<void>(
        `/assignments/${encodeURIComponent(assignmentId)}/attachments/${encodeURIComponent(attachmentId)}`,
        { method: 'DELETE' },
      ),
    onSettled: () => qc.invalidateQueries({ queryKey: assignmentKeys.extraction(assignmentId) }),
  });
}

export function useCreateAssignment(idempotencyKey: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateAssignmentInput) =>
      api<AssignmentDetail>('/assignments', {
        method: 'POST',
        body: input,
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    onSuccess: (detail) => {
      qc.invalidateQueries({ queryKey: assignmentKeys.all });
      qc.setQueryData(assignmentKeys.detail(detail.id), detail);
    },
  });
}

export function useConfirmPrompt(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { promptText: string; subject?: string; grade?: Grade }) =>
      api<AssignmentDetail>(`/assignments/${encodeURIComponent(id)}/prompt`, { method: 'PATCH', body: input }),
    onSuccess: (detail) => {
      qc.invalidateQueries({ queryKey: assignmentKeys.all });
      qc.setQueryData(assignmentKeys.detail(id), detail);
    },
  });
}

export function useDeleteAssignment() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => api<void>(`/assignments/${encodeURIComponent(id)}`, { method: 'DELETE' }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: assignmentKeys.all });
      qc.invalidateQueries({ queryKey: ['statistics'] });
    },
  });
}
