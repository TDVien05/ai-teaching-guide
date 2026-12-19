import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { ClassSubmissionStatus, Classwork, ClassworkItem, DraftText, TeacherClasswork } from '../../lib/api/types';

const studentKey = ['classwork'] as const;
/** Nested under the teacher's classes key, so removing a member or a class also refreshes these. */
const teacherKey = (classId: string) => ['teacher', 'classes', classId, 'assignments'] as const;

export function useTeacherClasswork(classId: string) {
  return useQuery({ queryKey: teacherKey(classId), queryFn: () => api<TeacherClasswork[]>(`/teacher/classes/${classId}/assignments`) });
}

export function useCreateClasswork(classId: string) {
  const qc = useQueryClient();
  return useMutation({
    // With an id this edits that work (PUT replaces it; a missing dueAt removes the deadline).
    mutationFn: ({ id, ...body }: { id?: string; title: string; content: string; dueAt?: string }) =>
      id
        ? api<void>(`/teacher/classes/${classId}/assignments/${id}`, { method: 'PUT', body })
        : api<unknown>(`/teacher/classes/${classId}/assignments`, { method: 'POST', body }).then(() => undefined),
    onSuccess: () => qc.invalidateQueries({ queryKey: teacherKey(classId) }),
  });
}

export function useDeleteClasswork(classId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => api<void>(`/teacher/classes/${classId}/assignments/${id}`, { method: 'DELETE' }),
    onSuccess: (_, id) => {
      qc.removeQueries({ queryKey: [...teacherKey(classId), id] });
      return qc.invalidateQueries({ queryKey: teacherKey(classId), exact: true });
    },
  });
}

/** Every current member with their submission to one assignment. */
export function useSubmissionStatus(classId: string, id: string) {
  return useQuery({
    queryKey: [...teacherKey(classId), id, 'status'],
    queryFn: () => api<ClassSubmissionStatus[]>(`/teacher/classes/${classId}/assignments/${id}/status`),
  });
}

/** Reads the text of a Word, PDF or image file. The server does not keep the file or its name. */
export function useExtractDraft() {
  return useMutation({
    mutationFn: (file: File) => {
      const form = new FormData();
      form.append('file', file, 'draft');
      return api<DraftText>('/teacher/assignment-drafts/extract', { method: 'POST', body: form });
    },
  });
}

export function useClasswork() {
  return useQuery({ queryKey: studentKey, queryFn: () => api<ClassworkItem[]>('/classwork') });
}

export function useClassworkDetail(id: string) {
  return useQuery({ queryKey: [...studentKey, id], queryFn: () => api<Classwork>(`/classwork/${id}`) });
}

export function useSubmitClasswork(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (content: string) => api<Classwork>(`/classwork/${id}/submission`, { method: 'PUT', body: { content } }),
    onSuccess: (saved) => {
      qc.setQueryData([...studentKey, id], saved);
      return qc.invalidateQueries({ queryKey: studentKey, exact: true });
    },
  });
}
