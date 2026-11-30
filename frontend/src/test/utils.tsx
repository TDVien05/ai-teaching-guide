import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { routes } from '../app/router';

export function jsonResponse(body: unknown, status = 200): Response {
  return new Response(status === 204 ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

type Handler = (url: string, init: RequestInit) => Response | Promise<Response>;

/** Replaces the global fetch with a simple "METHOD /path" router. */
export function mockFetch(handlers: Record<string, Handler>) {
  const calls: { url: string; init: RequestInit }[] = [];
  const fn = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = typeof input === 'string' ? input : input.toString();
    calls.push({ url, init });
    const key = `${init.method ?? 'GET'} ${url.split('?')[0]}`;
    const handler = handlers[key];
    if (!handler) return jsonResponse({ code: 'NOT_FOUND', message: `No mock for ${key}` }, 404);
    return handler(url, init);
  });
  vi.stubGlobal('fetch', fn);
  // File uploads use XMLHttpRequest (for progress); answer them from the same handlers.
  vi.stubGlobal('XMLHttpRequest', class {
    status = 0;
    responseText = '';
    upload: { onprogress: ((event: ProgressEvent) => void) | null } = { onprogress: null };
    onload: (() => void) | null = null;
    onerror: (() => void) | null = null;
    private method = 'GET';
    private url = '';
    private contentType: string | null = null;
    private headers: Record<string, string> = {};
    open(method: string, url: string) {
      this.method = method;
      this.url = url;
    }
    setRequestHeader(name: string, value: string) {
      this.headers[name] = value;
    }
    getResponseHeader() {
      return this.contentType;
    }
    send(body: FormData) {
      void fn(this.url, { method: this.method, body, headers: this.headers }).then(async (response) => {
        this.status = response.status;
        this.contentType = response.headers.get('content-type');
        this.responseText = await response.text();
        this.onload?.();
      }, () => this.onerror?.());
    }
  });
  return { fn, calls };
}

export function renderRoute(path: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return { router, queryClient };
}
