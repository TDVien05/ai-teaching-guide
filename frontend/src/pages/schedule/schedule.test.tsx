import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { jsonResponse, mockFetch, renderRoute } from '../../test/utils';

const teacher = { id: 't1', username: 'giangvien', displayName: 'Giảng viên', role: 'TEACHER', grade: null, hasEmail: false, createdAt: '2026-12-01T00:00:00Z' };
const classroom = { id: 'c1', name: 'Ngữ văn 7A', joinCode: 'ABCD2345', memberCount: 1, createdAt: '2026-12-08T00:00:00Z' };
const session = { id: 's1', weekday: 2, startTime: '07:30:00', endTime: '09:00:00', startsOn: '2026-01-05', endsOn: '2026-05-31', room: 'Phòng 201', note: null, synced: false };

describe('teacher schedule', () => {
  it('lists sessions by weekday, adds one, and offers the Google link when it is configured', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/google/status': () => jsonResponse({ configured: true, linked: true }),
      'GET /api/v1/teacher/classes/c1/schedule': () => jsonResponse([session]),
      'POST /api/v1/teacher/classes/c1/schedule': () => jsonResponse({ ...session, id: 's2', weekday: 1 }, 201),
    });
    renderRoute('/teacher/schedule');

    const day = await screen.findByRole('region', { name: 'Thứ ba' });
    expect(within(day).getByText('07:30–09:00')).toBeInTheDocument();
    expect(within(day).getByText('Phòng 201')).toBeInTheDocument();
    // Linked and not yet in Google: the row says so, in words.
    expect(within(day).getByText(/Chưa đồng bộ/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Hủy liên kết' })).toBeInTheDocument();

    // One date, one session: the weekday comes from the date (2026-01-05 is a Monday).
    await userEvent.type(screen.getByLabelText('Ngày học'), '2026-01-05');
    await userEvent.click(screen.getByRole('button', { name: 'Thêm buổi học' }));

    const post = calls.find((call) => call.init.method === 'POST')!;
    expect(JSON.parse(String(post.init.body))).toMatchObject({ weekday: 1, startTime: '07:30', endTime: '09:00', startsOn: '2026-01-05', endsOn: '2026-01-05' });
  });

  it('adds one weekly series on several weekdays that share the same time', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/google/status': () => jsonResponse({ configured: false, linked: false }),
      'GET /api/v1/teacher/classes/c1/schedule': () => jsonResponse([]),
      'POST /api/v1/teacher/classes/c1/schedule': () => jsonResponse(session, 201),
    });
    renderRoute('/teacher/schedule');

    await userEvent.click(await screen.findByRole('button', { name: 'Lặp lại hằng tuần' }));
    await userEvent.type(screen.getByLabelText('Bắt đầu từ ngày'), '2026-01-05');
    await userEvent.type(screen.getByLabelText('Lặp đến ngày'), '2026-05-31');
    // The weekday of the start date (Monday) is already on; add Wednesday.
    expect(screen.getByRole('button', { name: 'Thứ hai' })).toHaveAttribute('aria-pressed', 'true');
    await userEvent.click(screen.getByRole('button', { name: 'Thứ tư' }));
    await userEvent.click(screen.getByRole('button', { name: 'Thêm 2 buổi học' }));

    expect(await screen.findByText('Đã thêm 2 buổi học.')).toBeInTheDocument();
    const posts = calls.filter((call) => call.init.method === 'POST').map((call) => JSON.parse(String(call.init.body)));
    expect(posts.map((post) => post.weekday)).toEqual([1, 3]);
    expect(posts.every((post) => post.startsOn === '2026-01-05' && post.endsOn === '2026-05-31' && post.startTime === '07:30')).toBe(true);
  });

  it('refuses a weekday that never occurs in the chosen dates', async () => {
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/google/status': () => jsonResponse({ configured: false, linked: false }),
      'GET /api/v1/teacher/classes/c1/schedule': () => jsonResponse([]),
    });
    renderRoute('/teacher/schedule');

    await userEvent.click(await screen.findByRole('button', { name: 'Lặp lại hằng tuần' }));
    await userEvent.type(screen.getByLabelText('Bắt đầu từ ngày'), '2026-01-05');
    await userEvent.type(screen.getByLabelText('Lặp đến ngày'), '2026-01-06');
    await userEvent.click(screen.getByRole('button', { name: 'Chủ nhật' }));
    await userEvent.click(screen.getByRole('button', { name: 'Thêm 2 buổi học' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('không có buổi nào vào chủ nhật');
  });

  it('says linking is unavailable when the server has no Google settings', async () => {
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/google/status': () => jsonResponse({ configured: false, linked: false }),
      'GET /api/v1/teacher/classes/c1/schedule': () => jsonResponse([]),
    });
    renderRoute('/teacher/schedule');

    expect(await screen.findByText(/chưa được cấu hình trên hệ thống/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Liên kết Google Calendar' })).not.toBeInTheDocument();
    expect(await screen.findByText('Lớp chưa có buổi học nào')).toBeInTheDocument();
  });
});
