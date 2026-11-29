import { QueryClient } from '@tanstack/react-query';
import { ApiError } from '../lib/api/client';

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // Do not retry 4xx errors (permissions, not found...); only retry network/5xx errors, at most 2 times.
      retry: (failureCount, error) => {
        if (error instanceof ApiError && error.status >= 400 && error.status < 500) return false;
        return failureCount < 2;
      },
      refetchOnWindowFocus: false,
    },
    mutations: { retry: false },
  },
});
