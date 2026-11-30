// Shared HTTP client. Relative base URL /api/v1 (same origin through Nginx), HttpOnly session cookie.
// CSRF: read the XSRF-TOKEN cookie and send it back in the X-XSRF-TOKEN header on every write.

export const API_BASE = '/api/v1';
const CSRF_COOKIE = 'XSRF-TOKEN';
const CSRF_HEADER = 'X-XSRF-TOKEN';

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly requestId?: string;
  readonly fieldErrors?: Record<string, string>;

  constructor(status: number, code: string, message: string, requestId?: string, fieldErrors?: Record<string, string>) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.requestId = requestId;
    this.fieldErrors = fieldErrors;
  }
}

const FALLBACK_MESSAGES: Record<number, string> = {
  400: 'Dữ liệu gửi lên chưa hợp lệ.',
  401: 'Em cần đăng nhập để tiếp tục.',
  403: 'Em không có quyền thực hiện thao tác này.',
  404: 'Không tìm thấy nội dung em yêu cầu.',
  413: 'Tệp quá lớn. Em hãy chọn tệp nhỏ hơn nhé.',
  422: 'Em hãy kiểm tra và xác nhận lại nội dung đề bài nhé.',
  429: 'Em đã dùng hết lượt cho hôm nay hoặc thao tác quá nhanh. Thử lại sau nhé.',
  502: 'Hệ thống AI đang tạm gián đoạn. Bài của em vẫn được lưu.',
  503: 'Hệ thống đang tạm gián đoạn. Em thử lại sau ít phút nhé.',
};

export function readCookie(name: string): string | undefined {
  const prefix = `${name}=`;
  for (const part of document.cookie.split(';')) {
    const trimmed = part.trim();
    if (trimmed.startsWith(prefix)) return decodeURIComponent(trimmed.slice(prefix.length));
  }
  return undefined;
}

async function refreshCsrfToken(): Promise<void> {
  await fetch(`${API_BASE}/auth/csrf`, { credentials: 'same-origin' });
}

type Method = 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE';

export interface RequestOptions {
  method?: Method;
  body?: unknown;
  headers?: Record<string, string>;
  signal?: AbortSignal;
}

async function toApiError(res: Response): Promise<ApiError> {
  let payload: { code?: string; message?: string; requestId?: string; fieldErrors?: Record<string, string> } = {};
  try {
    if (res.headers.get('content-type')?.includes('application/json')) payload = await res.json();
  } catch {
    // the body is not JSON (e.g. a proxy error page) -> use the default message
  }
  const code = payload.code ?? `HTTP_${res.status}`;
  const knownMessage = code === 'LLM_NOT_CONFIGURED'
    ? 'Tính năng AI chưa được cấu hình. Em hãy nhờ người quản trị thiết lập OpenRouter nhé.'
    : code === 'QUOTA_EXCEEDED'
      ? 'Em đã dùng hết lượt hỏi AI hôm nay. Hãy thử lại vào ngày mai nhé.'
      : code === 'AI_UNAVAILABLE'
        ? 'Trợ giảng đang gặp sự cố. Em hãy thử lại sau ít phút nhé.'
        : undefined;
  return new ApiError(
    res.status,
    code,
    payload.message ?? knownMessage ?? FALLBACK_MESSAGES[res.status] ?? 'Đã có lỗi xảy ra. Em thử lại sau nhé.',
    payload.requestId ?? res.headers.get('x-request-id') ?? undefined,
    payload.fieldErrors,
  );
}

export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET';
  const isWrite = method !== 'GET';
  if (isWrite && !readCookie(CSRF_COOKIE)) await refreshCsrfToken();

  // FormData (file upload): let the browser set the multipart Content-Type with its boundary.
  const isForm = typeof FormData !== 'undefined' && options.body instanceof FormData;
  const send = () =>
    fetch(`${API_BASE}${path}`, {
      method,
      credentials: 'same-origin',
      signal: options.signal,
      headers: {
        Accept: 'application/json',
        ...(options.body !== undefined && !isForm ? { 'Content-Type': 'application/json' } : {}),
        ...(isWrite ? { [CSRF_HEADER]: readCookie(CSRF_COOKIE) ?? '' } : {}),
        ...options.headers,
      },
      body: options.body === undefined ? undefined : isForm ? (options.body as FormData) : JSON.stringify(options.body),
    });

  let res: Response;
  try {
    res = await send();
    if (isWrite && res.status === 403) {
      const err = await toApiError(res.clone());
      if (err.code === 'CSRF_INVALID') {
        // Token expired or rotated after login: fetch a new token and retry exactly once.
        await refreshCsrfToken();
        res = await send();
      }
    }
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') throw e;
    throw new ApiError(0, 'NETWORK_ERROR', 'Không kết nối được máy chủ. Em kiểm tra mạng rồi thử lại nhé.');
  }

  if (!res.ok) throw await toApiError(res);
  if (res.status === 204) return undefined as T;
  return (await res.json()) as T;
}

function sendForm(path: string, form: FormData, onProgress: (percent: number) => void): Promise<Response> {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', `${API_BASE}${path}`);
    xhr.setRequestHeader('Accept', 'application/json');
    xhr.setRequestHeader(CSRF_HEADER, readCookie(CSRF_COOKIE) ?? '');
    xhr.upload.onprogress = (event) => {
      if (event.lengthComputable && event.total > 0) onProgress(Math.round((event.loaded / event.total) * 100));
    };
    xhr.onload = () => {
      // Rebuild a Response so errors are read the same way as for fetch.
      const contentType = xhr.getResponseHeader('content-type');
      resolve(new Response(xhr.status === 204 ? null : xhr.responseText, {
        status: xhr.status,
        headers: contentType ? { 'content-type': contentType } : {},
      }));
    };
    xhr.onerror = () => reject(new ApiError(0, 'NETWORK_ERROR', 'Không kết nối được máy chủ. Em kiểm tra mạng rồi thử lại nhé.'));
    xhr.send(form);
  });
}

/** POST a file and report the share of it that has been sent. */
export async function apiUpload<T>(path: string, form: FormData, onProgress: (percent: number) => void): Promise<T> {
  if (!readCookie(CSRF_COOKIE)) await refreshCsrfToken();
  let res = await sendForm(path, form, onProgress);
  if (res.status === 403 && (await toApiError(res.clone())).code === 'CSRF_INVALID') {
    await refreshCsrfToken();
    res = await sendForm(path, form, onProgress);
  }
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as T;
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  return 'Đã có lỗi xảy ra. Em thử lại sau nhé.';
}
