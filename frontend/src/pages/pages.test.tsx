import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { jsonResponse, mockFetch, renderRoute } from '../test/utils';

const user = { id: 'u1', username: 'meocon', displayName: 'Mèo Con', role: 'STUDENT', grade: 7, hasEmail: false, createdAt: '2026-10-01T00:00:00Z' };
const unauthenticated = () => jsonResponse({ code: 'UNAUTHENTICATED', message: 'Em cần đăng nhập để tiếp tục.' }, 401);

describe('routing & pages', () => {
  it('redirects anonymous users to the Vietnamese login page', async () => {
    mockFetch({ 'GET /api/v1/me': unauthenticated });
    const { router } = renderRoute('/statistics');
    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
  });

  it('shows the landing page to visitors who open the home page', async () => {
    mockFetch({ 'GET /api/v1/me': unauthenticated });
    const { router } = renderRoute('/');
    expect(await screen.findByRole('heading', { level: 1, name: /Học Ngữ văn/ })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/welcome');
    expect(screen.getAllByRole('link', { name: 'Bắt đầu học' })[0]).toHaveAttribute('href', '/register');
  });

  it('logs in and shows the dashboard empty state', async () => {
    let loggedIn = false;
    mockFetch({
      'GET /api/v1/me': () => (loggedIn ? jsonResponse(user) : unauthenticated()),
      'GET /api/v1/auth/csrf': () => {
        document.cookie = 'XSRF-TOKEN=t; path=/';
        return new Response(null, { status: 204 });
      },
      'POST /api/v1/auth/login': () => {
        loggedIn = true;
        return jsonResponse(user);
      },
      'GET /api/v1/assignments': () => jsonResponse({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
    });
    renderRoute('/login');
    await userEvent.type(await screen.findByLabelText('Tên đăng nhập'), 'meocon');
    await userEvent.type(screen.getByLabelText('Mật khẩu'), 'matkhau-an-toan');
    await userEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }));

    expect(await screen.findByRole('heading', { name: 'Hôm nay em muốn học gì?' })).toBeInTheDocument();
    expect(screen.getByLabelText('Tin nhắn cho trợ giảng')).toBeInTheDocument();
  });

  it('shows the backend error message when login fails', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    mockFetch({
      'GET /api/v1/me': unauthenticated,
      'POST /api/v1/auth/login': () =>
        jsonResponse({ code: 'INVALID_CREDENTIALS', message: 'Tên đăng nhập hoặc mật khẩu chưa đúng.' }, 401),
    });
    renderRoute('/login');
    await userEvent.type(await screen.findByLabelText('Tên đăng nhập'), 'meocon');
    await userEvent.type(screen.getByLabelText('Mật khẩu'), 'sai');
    await userEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Tên đăng nhập hoặc mật khẩu chưa đúng.');
  });

  it('register button stays disabled until guardian acknowledgement is checked', async () => {
    mockFetch({ 'GET /api/v1/me': unauthenticated });
    renderRoute('/register');
    const submit = await screen.findByRole('button', { name: 'Tạo tài khoản' });
    expect(submit).toBeDisabled();
    await userEvent.click(screen.getByLabelText(/đã đọc thông báo này/));
    expect(submit).toBeEnabled();
  });

  it('sends a new student to the profile step before the app and lets them in once it is done', async () => {
    let profile: Record<string, unknown> = { ...user, displayName: 'meocon', grade: null, profileComplete: false };
    document.cookie = 'XSRF-TOKEN=t; path=/';
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(profile),
      'PATCH /api/v1/me': () => {
        profile = { ...profile, displayName: 'Mèo Con', grade: 7, profileComplete: true };
        return jsonResponse(profile);
      },
      'GET /api/v1/assignments': () => jsonResponse({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }),
    });
    const { router } = renderRoute('/assignments');
    expect(await screen.findByRole('heading', { name: 'Hoàn thiện hồ sơ của em' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/onboarding');
    const start = screen.getByRole('button', { name: 'Bắt đầu học' });
    expect(start).toBeDisabled();
    await userEvent.clear(screen.getByLabelText('Bút danh'));
    await userEvent.type(screen.getByLabelText('Bút danh'), 'Mèo Con');
    await userEvent.click(screen.getByLabelText('Lớp 7'));
    await userEvent.click(start);
    expect(await screen.findByRole('heading', { name: 'Hôm nay em muốn học gì?' })).toBeInTheDocument();
  });

  it('confirm page shows per-page extraction status, figure info and warnings for uploaded files', async () => {
    const detail = {
      id: 'a2', title: 'Bài từ tệp', subject: 'Ngữ văn', grade: 8, inputType: 'PDF', status: 'DRAFT',
      draftPromptText: 'Bai 2', confirmedPromptText: null, confirmedAt: null,
      createdAt: '2026-10-01T00:00:00Z', updatedAt: '2026-10-01T00:00:00Z', roadmap: null,
    };
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(user),
      'GET /api/v1/assignments/a2': () => jsonResponse(detail),
      'GET /api/v1/assignments/a2/extraction': () =>
        jsonResponse({
          assignmentId: 'a2', inputType: 'PDF', requiresConfirmation: true, processing: false,
          text: 'Bai 2: Doc bai ca dao.\n[Mô tả hình – trang 1]\n- Tranh vẽ một em bé tưới cây',
          warnings: ['Trang 2 mờ hoặc không đọc được chữ.'],
          attachments: [{
            id: 'f1', mediaType: 'application/pdf', sizeBytes: 204800, pageCount: 2, scanStatus: 'CLEAN',
            extractionStatus: 'DONE', warnings: [], chunks: 3, chunksEmbedded: 3, fileDeleted: false,
            expiresAt: null, createdAt: '2026-10-01T00:00:00Z',
            pages: [
              { pageNumber: 1, kind: 'MIXED', textMethod: 'TEXT_LAYER', hasFigures: true, charCount: 40 },
              { pageNumber: 2, kind: 'SCANNED', textMethod: 'NONE', hasFigures: false, charCount: 0 },
            ],
          }],
        }),
    });
    renderRoute('/assignments/a2/confirm');
    expect(await screen.findByText('Đã đọc xong')).toBeInTheDocument();
    expect(screen.getByText(/Trang 1: chữ \+ hình · Trang 2: ảnh scan/)).toBeInTheDocument();
    expect(screen.getByText(/đã mô tả hình ở 1 trang/)).toBeInTheDocument();
    expect(screen.getByText('Trang 2 mờ hoặc không đọc được chữ.')).toBeInTheDocument();
    await waitFor(() =>
      expect(screen.getByLabelText('Nội dung đề bài')).toHaveValue(
        'Bai 2: Doc bai ca dao.\n[Mô tả hình – trang 1]\n- Tranh vẽ một em bé tưới cây',
      ),
    );
    expect(screen.getByRole('button', { name: 'Em đã kiểm tra, xác nhận đề' })).toBeEnabled();
  });

  it('lets students chat without uploading an assignment', async () => {
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(user),
    });
    renderRoute('/');
    expect(await screen.findByRole('heading', { name: 'Hôm nay em muốn học gì?' })).toBeInTheDocument();
    expect(screen.getByLabelText('Tin nhắn cho trợ giảng')).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Gửi tin nhắn' })).toBeDisabled();
  });

  it('roadmap page surfaces LLM_NOT_CONFIGURED without inventing a roadmap', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(user),
      'GET /api/v1/assignments/a1': () =>
        jsonResponse({
          id: 'a1', title: 'Cảm nhận bài ca dao', subject: 'Ngữ văn', grade: 7, inputType: 'TEXT', status: 'CONFIRMED',
          draftPromptText: 'Đề', confirmedPromptText: 'Đề', confirmedAt: '2026-10-01T00:00:00Z',
          createdAt: '2026-10-01T00:00:00Z', updatedAt: '2026-10-01T00:00:00Z', roadmap: null,
        }),
      'POST /api/v1/assignments/a1/roadmap': () =>
        jsonResponse({ code: 'LLM_NOT_CONFIGURED', message: 'Tính năng AI chưa được cấu hình.' }, 503),
    });
    renderRoute('/assignments/a1');
    await userEvent.click(await screen.findByRole('button', { name: 'Tạo lộ trình học' }));
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Tính năng AI chưa được cấu hình.'));
    expect(screen.queryByText('Các bước em sẽ làm')).not.toBeInTheDocument();
  });
});
