import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api/client';
import type { ClassMember, JoinedClass, TeacherClass } from '../../lib/api/types';

const teacherClassesKey = ['teacher', 'classes'] as const;
const joinedClassesKey = ['classes'] as const;

export function useTeacherClasses() {
  return useQuery({ queryKey: teacherClassesKey, queryFn: () => api<TeacherClass[]>('/teacher/classes') });
}

export function useClassMembers(classId: string) {
  return useQuery({
    queryKey: [...teacherClassesKey, classId, 'members'],
    queryFn: () => api<ClassMember[]>(`/teacher/classes/${classId}/members`),
  });
}

export function useCreateClass() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { name: string; joinPassword: string }) =>
      api<TeacherClass>('/teacher/classes', { method: 'POST', body: input }),
    onSuccess: () => qc.invalidateQueries({ queryKey: teacherClassesKey }),
  });
}

export function useRenameClass(classId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (name: string) => api<void>(`/teacher/classes/${classId}/name`, { method: 'PUT', body: { name } }),
    // By prefix this also refreshes the schedule.
    onSuccess: () => qc.invalidateQueries({ queryKey: teacherClassesKey }),
  });
}

export function useChangeClassPassword(classId: string) {
  return useMutation({
    mutationFn: (joinPassword: string) =>
      api<void>(`/teacher/classes/${classId}/password`, { method: 'PUT', body: { joinPassword } }),
  });
}

export function useRemoveMember(classId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (memberId: string) => api<void>(`/teacher/classes/${classId}/members/${memberId}`, { method: 'DELETE' }),
    // Also refreshes the member list and the member count.
    onSuccess: () => qc.invalidateQueries({ queryKey: teacherClassesKey }),
  });
}

export function useDeleteClass() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (classId: string) => api<void>(`/teacher/classes/${classId}`, { method: 'DELETE' }),
    onSuccess: (_, classId) => {
      // The deleted class's members must not be fetched again; only reload the list.
      qc.removeQueries({ queryKey: [...teacherClassesKey, classId] });
      return qc.invalidateQueries({ queryKey: teacherClassesKey, exact: true });
    },
  });
}

export function useLeaveClass() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (classId: string) => api<void>(`/classes/${classId}/membership`, { method: 'DELETE' }),
    onSuccess: () => {
      qc.removeQueries({ queryKey: ['classwork'] });
      return qc.invalidateQueries({ queryKey: joinedClassesKey });
    },
  });
}

export function useJoinedClasses() {
  return useQuery({ queryKey: joinedClassesKey, queryFn: () => api<JoinedClass[]>('/classes') });
}

export function useJoinClass() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { code: string; password: string }) =>
      api<JoinedClass>('/classes/join', { method: 'POST', body: input }),
    onSuccess: () => {
      qc.removeQueries({ queryKey: ['classwork'] });
      return qc.invalidateQueries({ queryKey: joinedClassesKey });
    },
  });
}
