import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, api } from '../../lib/api/client';
import type { Grade, User } from '../../lib/api/types';

export const meQueryKey = ['me'] as const;

export interface RegisterInput {
  username: string;
  password: string;
  guardianAcknowledged: boolean;
  /** Optional: asked on the profile step after sign-up instead. */
  displayName?: string;
  grade?: Grade;
  email?: string;
}

/** Current profile; returns null instead of an error when signed out (401). */
export function useMe() {
  return useQuery({
    queryKey: meQueryKey,
    queryFn: async () => {
      try {
        return await api<User>('/me');
      } catch (e) {
        if (e instanceof ApiError && e.status === 401) return null;
        throw e;
      }
    },
    staleTime: 60_000,
  });
}

export function useLogin() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { username: string; password: string }) =>
      api<User>('/auth/login', { method: 'POST', body: input }),
    onSuccess: (user) => {
      qc.clear();
      qc.setQueryData(meQueryKey, user);
    },
  });
}

export function useRegister() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: RegisterInput) =>
      api<User>('/auth/register', { method: 'POST', body: { ...input, email: input.email || undefined } }),
    onSuccess: (user) => {
      qc.clear();
      qc.setQueryData(meQueryKey, user);
    },
  });
}

export function useLogout() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => api<void>('/auth/logout', { method: 'POST' }),
    onSettled: () => {
      qc.clear();
      qc.setQueryData(meQueryKey, null);
    },
  });
}

export function useUpdateProfile() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { displayName?: string; grade?: Grade }) => api<User>('/me', { method: 'PATCH', body: input }),
    onSuccess: (user) => qc.setQueryData(meQueryKey, user),
  });
}

export function useDeleteAccount() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (password: string) => api<void>('/me', { method: 'DELETE', body: { password } }),
    onSuccess: () => {
      qc.clear();
      qc.setQueryData(meQueryKey, null);
    },
  });
}
