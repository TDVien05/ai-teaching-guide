import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { jsonResponse, mockFetch, renderRoute } from '../../test/utils';

const teacher = { id: 't1', username: 'giangvien', displayName: 'Giảng viên', role: 'TEACHER', grade: null, hasEmail: false, createdAt: '2026-12-01T00:00:00Z' };
const admin = { ...teacher, id: 'a1', username: 'quantri', displayName: 'Quản trị', role: 'ADMIN' };

describe('system feedback', () => {
  it('lets a teacher send feedback about the system', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([]),
      'POST /api/v1/teacher/feedback': () => jsonResponse({ id: 'f1', message: 'Cảm ơn thầy/cô đã góp ý!' }, 201),
    });
    renderRoute('/teacher/feedback');

    const send = await screen.findByRole('button', { name: 'Gửi góp ý' });
    expect(send).toBeDisabled();
    await userEvent.type(screen.getByLabelText('Nội dung'), 'Trang bài tập tải chậm.');
    await userEvent.click(send);

    expect(await screen.findByText('Cảm ơn thầy/cô đã góp ý!')).toBeInTheDocument();
    const post = calls.find((call) => call.init.method === 'POST')!;
    expect(JSON.parse(String(post.init.body))).toEqual({ category: 'BUG', comment: 'Trang bài tập tải chậm.' });
    expect(screen.getByLabelText('Nội dung')).toHaveValue('');
  });

  it('shows an admin what teachers sent, without who sent it', async () => {
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(admin),
      'GET /api/v1/admin/feedback': () => jsonResponse([
        { category: 'OTHER', comment: 'Nên có chế độ xem trước đề.', senderRole: 'TEACHER', createdAt: '2026-12-14T08:00:00Z' },
        { category: 'BUG', comment: 'Không tải được tệp Word.', senderRole: 'TEACHER', createdAt: '2026-12-13T08:00:00Z' },
      ]),
    });
    renderRoute('/admin/feedback');

    expect(await screen.findByText('Nên có chế độ xem trước đề.')).toBeInTheDocument();
    expect(screen.getByText('Không tải được tệp Word.')).toBeInTheDocument();
    expect(screen.getByText('Lỗi hệ thống')).toBeInTheDocument();
    expect(screen.getAllByText(/Giảng viên/).length).toBeGreaterThanOrEqual(2);
  });

  it('keeps students out of both pages', async () => {
    mockFetch({ 'GET /api/v1/me': () => jsonResponse({ ...teacher, role: 'STUDENT', grade: 7 }) });
    const { router } = renderRoute('/teacher/feedback');
    expect(await screen.findByRole('heading', { name: 'Hôm nay em muốn học gì?' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
  });
});
