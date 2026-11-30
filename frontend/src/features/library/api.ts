import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { api, apiUpload } from '../../lib/api/client';
import type { Grade, LibraryDocument } from '../../lib/api/types';

const documentsKey = ['admin', 'documents'] as const;
const PROGRESS_POLL_MS = 700;

/** Polls only while a document is still being processed. */
export function useLibraryDocuments() {
  return useQuery({
    queryKey: documentsKey,
    queryFn: () => api<LibraryDocument[]>('/admin/documents'),
    refetchInterval: (query) => (query.state.data?.some((d) => d.status === 'PROCESSING') ? PROGRESS_POLL_MS : false),
  });
}

/** `transferPercent` is how much of the file has been sent; processing progress comes from the document itself. */
export function useUploadDocument() {
  const qc = useQueryClient();
  const [transferPercent, setTransferPercent] = useState(0);
  const mutation = useMutation({
    mutationFn: (input: { title: string; grade: Grade; file: File }) => {
      setTransferPercent(0);
      const form = new FormData();
      form.append('title', input.title);
      form.append('grade', String(input.grade));
      // The server ignores file names; send a fixed one so the original name never leaves the browser.
      form.append('file', input.file, 'document.pdf');
      return apiUpload<LibraryDocument>('/admin/documents', form, setTransferPercent);
    },
    onSuccess: async (document) => {
      // Show the new row at once, then let polling follow its progress.
      await qc.cancelQueries({ queryKey: documentsKey });
      qc.setQueryData<LibraryDocument[]>(documentsKey, (list = []) => [document, ...list.filter((d) => d.id !== document.id)]);
      void qc.invalidateQueries({ queryKey: documentsKey });
    },
  });
  return { ...mutation, transferPercent };
}

/** Starts or retries the knowledge graph of a stored document. */
export function useBuildGraph() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => api<LibraryDocument>(`/admin/documents/${id}/knowledge-graph`, { method: 'POST' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: documentsKey }),
  });
}

export function useDeleteDocument() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => api<void>(`/admin/documents/${id}`, { method: 'DELETE' }),
    onSuccess: () => qc.invalidateQueries({ queryKey: documentsKey }),
  });
}
