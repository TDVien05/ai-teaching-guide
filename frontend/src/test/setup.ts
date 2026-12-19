import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterAll, afterEach, beforeEach, vi } from 'vitest';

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

// jsdom lacks these browser APIs. Reporting "reduce motion" makes every animation and Lenis take their
// no-motion path, so tests see the final UI immediately.
class NoopObserver {
  observe() {}
  unobserve() {}
  disconnect() {}
  takeRecords() {
    return [];
  }
}

// Assigned when this file loads, not in beforeEach: GSAP calls matchMedia as soon as it is imported.
Object.assign(window, {
  IntersectionObserver: NoopObserver,
  ResizeObserver: NoopObserver,
  matchMedia: (query: string) => ({
    // Only the "(prefers-reduced-motion: reduce)" query matches.
    matches: query.includes('prefers-reduced-motion: reduce'),
    media: query,
    onchange: null,
    addEventListener: () => {},
    removeEventListener: () => {},
    addListener: () => {},
    removeListener: () => {},
    dispatchEvent: () => false,
  }),
});

// jsdom has no modal dialog methods. Only the open state matters in tests.
Object.assign(HTMLDialogElement.prototype, {
  showModal(this: HTMLDialogElement) {
    this.open = true;
  },
  close(this: HTMLDialogElement) {
    this.open = false;
  },
});

// jsdom has no canvas; the WebGL specular buttons simply stay unlit in tests.
HTMLCanvasElement.prototype.getContext = (() => null) as unknown as HTMLCanvasElement['getContext'];

// ScrollTrigger polls with setInterval; a tick after jsdom is closed throws "requestAnimationFrame is not defined".
// Imported here and not at the top, because GSAP needs the matchMedia stub above.
afterAll(async () => {
  const { gsap } = await import('gsap');
  // Only set in test files whose components registered the plugin.
  (gsap.core as unknown as { globals(): { ScrollTrigger?: { disable(): void } } }).globals().ScrollTrigger?.disable();
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  document.cookie.split(';').forEach((c) => {
    const name = c.split('=')[0]?.trim();
    if (name) document.cookie = `${name}=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/`;
  });
});
