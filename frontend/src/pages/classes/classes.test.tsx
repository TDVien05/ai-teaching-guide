import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { jsonResponse, mockFetch, renderRoute } from '../../test/utils';

const teacher = { id: 't1', username: 'giangvien', displayName: 'Giảng viên', role: 'TEACHER', grade: null, hasEmail: false, createdAt: '2026-12-01T00:00:00Z' };
const student = { ...teacher, id: 'u1', username: 'meocon', displayName: 'Mèo Con', role: 'STUDENT', grade: 7 };
const classroom = { id: 'c1', name: 'Ngữ văn 7A', joinCode: 'ABCD2345', memberCount: 1, createdAt: '2026-12-08T00:00:00Z' };

describe('classes', () => {
  it('lands a teacher on their classes and shows the members on request', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/members': () => jsonResponse([{ id: 'm1', displayName: 'Mèo Con', joinedAt: '2026-12-08T00:00:00Z' }]),
    });
    const { router } = renderRoute('/teacher');

    expect(await screen.findByRole('heading', { name: 'Ngữ văn 7A' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/teacher/classes');
    await userEvent.click(screen.getByRole('button', { name: 'Xem danh sách' }));
    expect(await screen.findByText('Mèo Con')).toBeInTheDocument();
  });

  it('searches classes by name without diacritics', async () => {
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
    });
    renderRoute('/teacher/classes');

    const search = await screen.findByLabelText('Tìm lớp');
    await userEvent.type(search, 'ngu van');
    expect(screen.getByRole('heading', { name: 'Ngữ văn 7A' })).toBeInTheDocument();
    await userEvent.type(search, ' 9');
    expect(screen.queryByRole('heading', { name: 'Ngữ văn 7A' })).not.toBeInTheDocument();
    expect(screen.getByText('Không tìm thấy lớp phù hợp.')).toBeInTheDocument();
  });

  it('keeps students out of the teacher workspace', async () => {
    const { calls } = mockFetch({ 'GET /api/v1/me': () => jsonResponse(student) });
    const { router } = renderRoute('/teacher/classes');
    expect(await screen.findByRole('heading', { name: 'Hôm nay em muốn học gì?' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/');
    expect(calls.some((call) => call.url.includes('/teacher/'))).toBe(false);
  });

  it('removes a member and deletes a class only after confirmation', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    let members = [{ id: 'm1', displayName: 'Mèo Con', joinedAt: '2026-12-08T00:00:00Z' }];
    let classes = [classroom];
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse(classes),
      'GET /api/v1/teacher/classes/c1/members': () => jsonResponse(members),
      'DELETE /api/v1/teacher/classes/c1/members/m1': () => {
        members = [];
        return jsonResponse(null, 204);
      },
      'DELETE /api/v1/teacher/classes/c1': () => {
        classes = [];
        return jsonResponse(null, 204);
      },
    });
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    renderRoute('/teacher/classes');

    await userEvent.click(await screen.findByRole('button', { name: 'Xóa lớp' }));
    expect(calls.some((call) => call.init.method === 'DELETE')).toBe(false);

    confirm.mockReturnValue(true);
    await userEvent.click(screen.getByRole('button', { name: 'Xem danh sách' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Xóa Mèo Con khỏi lớp' }));
    expect(await screen.findByText('Chưa có học sinh nào trong lớp.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Đóng' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Xóa lớp' }));
    expect(await screen.findByText('Chưa có lớp nào')).toBeInTheDocument();
    confirm.mockRestore();
  });

  it('lets a student leave a class', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    let classes = [{ id: 'c1', name: 'Ngữ văn 7A', teacherName: 'Giảng viên', joinedAt: '2026-12-08T00:00:00Z' }];
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(student),
      'GET /api/v1/classes': () => jsonResponse(classes),
      'DELETE /api/v1/classes/c1/membership': () => {
        classes = [];
        return jsonResponse(null, 204);
      },
    });
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true);
    renderRoute('/classes');

    await userEvent.click(await screen.findByRole('button', { name: 'Rời lớp' }));
    expect(await screen.findByText('Em chưa tham gia lớp nào')).toBeInTheDocument();
    confirm.mockRestore();
  });

  it('lets a student join a class with its code and password', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const joined = { id: 'c1', name: 'Ngữ văn 7A', teacherName: 'Giảng viên', joinedAt: '2026-12-08T00:00:00Z' };
    let member = false;
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(student),
      'GET /api/v1/classes': () => jsonResponse(member ? [joined] : []),
      'POST /api/v1/classes/join': () => {
        member = true;
        return jsonResponse(joined);
      },
    });
    renderRoute('/classes');

    await userEvent.type(await screen.findByLabelText('Mã lớp'), 'abcd2345');
    await userEvent.type(screen.getByLabelText('Mật khẩu lớp'), 'ca-dao-2026');
    await userEvent.click(screen.getByRole('button', { name: 'Tham gia lớp' }));

    expect(await screen.findByRole('heading', { name: 'Ngữ văn 7A' })).toBeInTheDocument();
    const join = calls.find((call) => call.url.endsWith('/classes/join'));
    expect(join?.init.body).toBe(JSON.stringify({ code: 'abcd2345', password: 'ca-dao-2026' }));
  });
});
