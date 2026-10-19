import { describe, expect, it } from 'vitest';
import { jsonResponse, mockFetch } from '../../test/utils';
import { ApiError, api } from './client';

describe('api client', () => {
  it('uses relative /api/v1 base and same-origin credentials', async () => {
    const { calls } = mockFetch({ 'GET /api/v1/system/status': () => jsonResponse({ status: 'ok' }) });
    await api('/system/status');
    expect(calls[0].url).toBe('/api/v1/system/status');
    expect(calls[0].init.credentials).toBe('same-origin');
  });

  it('fetches a CSRF token before the first write and sends it as header', async () => {
    const { calls } = mockFetch({
      'GET /api/v1/auth/csrf': () => {
        document.cookie = 'XSRF-TOKEN=token-123; path=/';
        return new Response(null, { status: 204 });
      },
      'PATCH /api/v1/me': () => jsonResponse({ id: 'u1' }),
    });
    await api('/me', { method: 'PATCH', body: { displayName: 'Mèo' } });
    expect(calls.map((c) => c.url)).toEqual(['/api/v1/auth/csrf', '/api/v1/me']);
    const headers = calls[1].init.headers as Record<string, string>;
    expect(headers['X-XSRF-TOKEN']).toBe('token-123');
    expect(headers['Content-Type']).toBe('application/json');
  });

  it('sends FormData uploads without forcing a JSON content type', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const { calls } = mockFetch({ 'POST /api/v1/assignments/a1/attachments': () => jsonResponse({ id: 'f1' }, 202) });
    const form = new FormData();
    form.append('file', new Blob(['%PDF-1.4'], { type: 'application/pdf' }), 'de.pdf');
    await api('/assignments/a1/attachments', { method: 'POST', body: form });
    const headers = calls[0].init.headers as Record<string, string>;
    expect(headers['Content-Type']).toBeUndefined();
    expect(headers['X-XSRF-TOKEN']).toBe('t');
    expect(calls[0].init.body).toBe(form);
  });

  it('retries once after CSRF_INVALID with a fresh token', async () => {
    document.cookie = 'XSRF-TOKEN=old; path=/';
    let attempts = 0;
    mockFetch({
      'GET /api/v1/auth/csrf': () => {
        document.cookie = 'XSRF-TOKEN=new; path=/';
        return new Response(null, { status: 204 });
      },
      'POST /api/v1/feedback': (_url, init) => {
        attempts += 1;
        const token = (init.headers as Record<string, string>)['X-XSRF-TOKEN'];
        return token === 'new'
          ? jsonResponse({ id: 'f1' }, 201)
          : jsonResponse({ code: 'CSRF_INVALID', message: 'x' }, 403);
      },
    });
    await expect(api('/feedback', { method: 'POST', body: {} })).resolves.toEqual({ id: 'f1' });
    expect(attempts).toBe(2);
  });

  it('maps backend error body to ApiError with Vietnamese message', async () => {
    mockFetch({
      'POST /api/v1/assignments/a1/roadmap': () =>
        jsonResponse({ code: 'LLM_NOT_CONFIGURED', message: 'Tính năng AI chưa được cấu hình.', requestId: 'r1' }, 503),
    });
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const error = (await api('/assignments/a1/roadmap', { method: 'POST' }).catch((e: unknown) => e)) as ApiError;
    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(503);
    expect(error.code).toBe('LLM_NOT_CONFIGURED');
    expect(error.message).toBe('Tính năng AI chưa được cấu hình.');
    expect(error.requestId).toBe('r1');
  });

  it('falls back to a Vietnamese message for non-JSON errors and network failures', async () => {
    mockFetch({ 'GET /api/v1/me': () => new Response('<html>Bad gateway</html>', { status: 502 }) });
    await expect(api('/me')).rejects.toMatchObject({ status: 502, message: expect.stringContaining('tạm gián đoạn') });

    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    await expect(api('/me')).rejects.toMatchObject({ code: 'NETWORK_ERROR' });
  });
});
