import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { jsonResponse, mockFetch, renderRoute } from '../../test/utils';

const admin = { id: 'a1', username: 'admin', displayName: 'Quản trị viên', role: 'ADMIN', grade: null, hasEmail: false, createdAt: '2026-10-01T00:00:00Z' };
const student = { ...admin, id: 'u1', username: 'meocon', displayName: 'Mèo Con', role: 'STUDENT', grade: 7 };
const STEPS = ['RECEIVE', 'CHECK_TYPE', 'SAFETY_SCAN', 'CHECK_PDF', 'STORE', 'TRANSCRIBE', 'EXTRACT', 'BUILD_GRAPH'];
const ready = { mediaType: 'application/pdf', status: 'READY', steps: STEPS, stepsDone: 8, currentStep: null, pagesRead: 0, canBuildGraph: false, graph: null, errorCode: null, errorMessage: null, createdAt: '2026-11-30T00:00:00Z' };
const unauthenticated = () => jsonResponse({ code: 'UNAUTHENTICATED', message: 'Em cần đăng nhập để tiếp tục.' }, 401);

describe('admin workspace', () => {
  it('sends an admin to the document workspace after login', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    let loggedIn = false;
    mockFetch({
      'GET /api/v1/me': () => (loggedIn ? jsonResponse(admin) : unauthenticated()),
      'POST /api/v1/auth/login': () => {
        loggedIn = true;
        return jsonResponse(admin);
      },
      'GET /api/v1/admin/documents': () => jsonResponse([]),
    });
    const { router } = renderRoute('/login');
    await userEvent.type(await screen.findByLabelText('Tên đăng nhập'), 'admin');
    await userEvent.type(screen.getByLabelText('Mật khẩu'), 'mat-khau-quan-tri');
    await userEvent.click(screen.getByRole('button', { name: 'Đăng nhập' }));

    expect(await screen.findByRole('heading', { name: 'Tải tài liệu lên' })).toBeInTheDocument();
    expect(await screen.findByText('Chưa có tài liệu nào')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/admin/documents');
  });

  it('keeps students out of the admin workspace', async () => {
    const { calls } = mockFetch({ 'GET /api/v1/me': () => jsonResponse(student) });
    const { router } = renderRoute('/admin/documents');
    expect(await screen.findByRole('heading', { name: 'Hôm nay em muốn học gì?' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
    expect(calls.some((call) => call.url.includes('/admin/'))).toBe(false);
  });

  it('groups documents by grade and filters them without diacritics', async () => {
    const doc = (id: string, title: string, grade: number) => ({ ...ready, id, title, grade, sizeBytes: 2_000_000, pageCount: 3 });
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(admin),
      'GET /api/v1/admin/documents': () => jsonResponse([doc('d1', 'Ca dao quê hương', 6), doc('d2', 'Đề đọc hiểu', 8)]),
    });
    renderRoute('/admin/documents');
    expect(await screen.findByRole('region', { name: 'Lớp 6' })).toHaveTextContent('Ca dao quê hương');
    expect(screen.getByRole('region', { name: 'Lớp 8' })).toHaveTextContent('Đề đọc hiểu');
    expect(screen.getByRole('region', { name: 'Lớp 8' })).toHaveTextContent('1,9 MB');

    await userEvent.type(screen.getByLabelText('Tìm theo tên tài liệu'), 'de doc');
    expect(screen.queryByRole('region', { name: 'Lớp 6' })).not.toBeInTheDocument();
    expect(screen.getByText('1 / 2 tài liệu')).toBeInTheDocument();

    await userEvent.selectOptions(screen.getByLabelText('Lọc theo lớp'), '6');
    expect(screen.getByText('Không tìm thấy tài liệu phù hợp')).toBeInTheDocument();
  });

  it('preselects the grade when adding from a group', async () => {
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(admin),
      'GET /api/v1/admin/documents': () => jsonResponse([{ ...ready, id: 'd2', title: 'Đề đọc hiểu', grade: 8, sizeBytes: 1, pageCount: 1 }]),
    });
    renderRoute('/admin/documents');
    expect(await screen.findByRole('region', { name: 'Lớp 8' })).toHaveTextContent('1 KB');
    await userEvent.click(screen.getByRole('button', { name: 'Thêm tài liệu lớp 8' }));
    expect(screen.getByLabelText('Lớp')).toHaveValue('8');
    await userEvent.click(screen.getByRole('button', { name: 'Hủy' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('uploads a PDF without the original file name and lists each task as it progresses', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const accepted = { ...ready, id: 'd1', title: 'Ca dao quê hương', grade: 6, sizeBytes: 5, pageCount: null, status: 'PROCESSING', stepsDone: 1, currentStep: 'CHECK_TYPE' };
    let server: object[] = [];
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(admin),
      'GET /api/v1/admin/documents': () => jsonResponse(server),
      'POST /api/v1/admin/documents': () => {
        server = [accepted];
        return jsonResponse(accepted, 202);
      },
    });
    renderRoute('/admin/documents');
    await userEvent.click(await screen.findByRole('button', { name: 'Tải tài liệu' }));
    await userEvent.type(screen.getByLabelText('Tên tài liệu'), 'Ca dao quê hương');
    await userEvent.upload(screen.getByLabelText('Tệp PDF'), new File(['%PDF-'], 'ten-rieng.pdf', { type: 'application/pdf' }));
    await userEvent.click(screen.getByRole('button', { name: 'Tải lên' }));

    const panel = await screen.findByRole('dialog', { name: 'Tiến trình tải lên' });
    expect(panel).toHaveTextContent('Đang xử lý, xong 1/8 tác vụ: Kiểm tra định dạng');
    expect(within(panel).getAllByRole('listitem')).toHaveLength(8);

    // Polling follows the AI reading the pages, then the finished graph.
    server = [{ ...accepted, pageCount: 2, stepsDone: 5, currentStep: 'TRANSCRIBE', pagesRead: 1 }];
    await waitFor(() => expect(panel).toHaveTextContent('xong 5/8 tác vụ: AI đọc từng trang (trang 1/2)'), { timeout: 3000 });
    server = [{ ...ready, id: 'd1', title: 'Ca dao quê hương', grade: 6, sizeBytes: 5, pageCount: 2, graph: { lessons: 1, texts: 1, exercises: 9, dropped: 2 } }];
    await waitFor(() => expect(panel).toHaveTextContent('Hoàn tất 8/8 tác vụ'), { timeout: 3000 });
    expect(panel).toHaveTextContent('1 bài học, 1 văn bản, 9 bài tập');

    const post = calls.find((call) => call.init.method === 'POST')!;
    const form = post.init.body as FormData;
    expect(form.get('title')).toBe('Ca dao quê hương');
    expect(form.get('grade')).toBe('6');
    expect((form.get('file') as File).name).toBe('document.pdf');

    await userEvent.click(within(panel).getByRole('button', { name: 'Đóng khung' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('adds a stored document to the knowledge graph only after confirmation', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(admin),
      'GET /api/v1/admin/documents': () => jsonResponse([{ ...ready, id: 's1', title: 'Tài liệu cũ', grade: 6, sizeBytes: 9, pageCount: 72, status: 'STORED', stepsDone: 5, canBuildGraph: true }]),
      'POST /api/v1/admin/documents/s1/knowledge-graph': () => jsonResponse({}, 202),
    });
    const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
    renderRoute('/admin/documents');
    const button = await screen.findByRole('button', { name: 'Đưa vào đồ thị tri thức: Tài liệu cũ' });
    await userEvent.click(button);
    expect(calls.some((call) => call.init.method === 'POST')).toBe(false);
    await userEvent.click(button);
    await waitFor(() => expect(calls.some((call) => call.url.endsWith('/s1/knowledge-graph'))).toBe(true));
    expect(confirm.mock.calls[0]![0]).toContain('72 trang');
  });

  it('shows where a failed document stopped and blocks deleting one that is still processing', async () => {
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(admin),
      'GET /api/v1/admin/documents': () => jsonResponse([
        { ...ready, id: 'f1', title: 'Tệp lỗi', grade: 6, sizeBytes: 9, pageCount: null, status: 'FAILED', stepsDone: 2, currentStep: 'SAFETY_SCAN', errorCode: 'FILE_REJECTED', errorMessage: 'Tệp có thành phần không an toàn.' },
        { ...ready, id: 'p1', title: 'Tệp đang chạy', grade: 6, sizeBytes: 9, pageCount: null, status: 'PROCESSING', stepsDone: 3, currentStep: 'CHECK_PDF' },
      ]),
    });
    renderRoute('/admin/documents');
    await userEvent.click(await screen.findByRole('button', { name: /Lỗi sau 2\/8 tác vụ.*Tệp lỗi/ }));
    expect(screen.getByText('Tệp có thành phần không an toàn.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Xóa Tệp đang chạy' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Xóa Tệp lỗi' })).toBeEnabled();
    expect(screen.getByRole('progressbar', { name: 'Tiến trình của Tệp đang chạy' })).toHaveAttribute('aria-valuenow', '3');
  });
});
