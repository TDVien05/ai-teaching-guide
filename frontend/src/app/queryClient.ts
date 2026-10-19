import { QueryClient } from '@tanstack/react-query';
import { ApiError } from '../lib/api/client';

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      // Không retry lỗi 4xx (quyền, không tìm thấy...) — chỉ retry lỗi mạng/5xx tối đa 2 lần.
      retry: (failureCount, error) => {
        if (error instanceof ApiError && error.status >= 400 && error.status < 500) return false;
        return failureCount < 2;
      },
      refetchOnWindowFocus: false,
    },
    mutations: { retry: false },
  },
});
