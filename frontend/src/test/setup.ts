import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach, beforeEach, vi } from 'vitest';

// React Router creates a Request when navigating. Node's undici Request rejects
// jsdom's AbortSignal, so provide the small Request surface used by memory-router
// tests without crossing those incompatible realms.
class MemoryRouterRequest {
  readonly url: string;
  readonly method: string;
  readonly signal: AbortSignal | null;
  readonly headers: Headers;

  constructor(input: RequestInfo | URL, init: RequestInit = {}) {
    this.url = new URL(typeof input === 'string' ? input : input.toString(), window.location.href).href;
    this.method = init.method ?? 'GET';
    this.signal = init.signal ?? null;
    this.headers = new Headers(init.headers);
  }
}

beforeEach(() => vi.stubGlobal('Request', MemoryRouterRequest));

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  document.cookie.split(';').forEach((c) => {
    const name = c.split('=')[0]?.trim();
    if (name) document.cookie = `${name}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`;
  });
});
