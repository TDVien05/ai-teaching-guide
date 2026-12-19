import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { jsonResponse, mockFetch, renderRoute } from '../../test/utils';

const teacher = { id: 't1', username: 'giangvien', displayName: 'Giảng viên', role: 'TEACHER', grade: null, hasEmail: false, createdAt: '2026-12-01T00:00:00Z' };
const student = { ...teacher, id: 'u1', username: 'meocon', displayName: 'Mèo Con', role: 'STUDENT', grade: 7 };
const classroom = { id: 'c1', name: 'Ngữ văn 7A', joinCode: 'ABCD2345', memberCount: 1, createdAt: '2026-12-08T00:00:00Z' };
const work = { id: 'a1', title: 'Cảm nhận ca dao', content: 'Công cha như núi Thái Sơn', dueAt: null, createdAt: '2026-12-08T00:00:00Z', submissionCount: 0 };

describe('classwork', () => {
  it('fills the assignment from a text file and publishes it with a deadline', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/assignments': () => jsonResponse([]),
      'POST /api/v1/teacher/classes/c1/assignments': () => jsonResponse(work, 201),
    });
    renderRoute('/teacher/classes/c1');

    await userEvent.type(await screen.findByLabelText('Tên bài tập'), 'Cảm nhận ca dao');
    await userEvent.upload(screen.getByLabelText('Tệp .txt'), new File(['Công cha như núi Thái Sơn'], 'de.txt', { type: 'text/plain' }));
    await waitFor(() => expect(screen.getByLabelText('Đề bài')).toHaveValue('Công cha như núi Thái Sơn'));
    await userEvent.type(screen.getByLabelText('Hạn nộp'), '2030-01-02T08:30');
    await userEvent.click(screen.getByRole('button', { name: 'Giao bài' }));

    await waitFor(() => expect(calls.some((call) => call.init.method === 'POST')).toBe(true));
    const body = JSON.parse(String(calls.find((call) => call.init.method === 'POST')?.init.body));
    expect(body.content).toBe('Công cha như núi Thái Sơn');
    expect(body.dueAt).toBe(new Date('2030-01-02T08:30').toISOString());
    // A text file is read in the browser, not uploaded.
    expect(calls.some((call) => call.url.includes('assignment-drafts'))).toBe(false);
  });

  it('uploads a Word file and puts the returned text in the assignment', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/assignments': () => jsonResponse([]),
      'POST /api/v1/teacher/assignment-drafts/extract': () => jsonResponse({ text: 'Đề đọc từ tệp Word', warnings: [] }),
    });
    renderRoute('/teacher/classes/c1');

    await userEvent.upload(await screen.findByLabelText('Word (.docx)'), new File(['x'], 'de.docx'));
    await waitFor(() => expect(screen.getByLabelText('Đề bài')).toHaveValue('Đề đọc từ tệp Word'));
    expect(calls.find((call) => call.url.includes('assignment-drafts'))?.init.body).toBeInstanceOf(FormData);
  });

  it('keeps the marking matrix and the AI switch in the browser only', async () => {
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/assignments': () => jsonResponse([work]),
    });
    renderRoute('/teacher/classes/c1');

    const toggle = await screen.findByRole('switch', { name: 'AI tự động chấm' });
    const before = calls.length;
    expect(toggle).toHaveAttribute('aria-checked', 'false');
    await userEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-checked', 'true');
    await userEvent.upload(screen.getByLabelText('Ma trận chấm'), new File(['x'], 'ma-tran.xlsx'));
    expect(screen.getByText(/chưa được gửi hay lưu/)).toBeInTheDocument();
    expect(screen.getByText('Chưa hoạt động')).toBeInTheDocument();
    expect(calls.length).toBe(before);
  });

  it('shows the refusal when a student submits after the deadline', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(student),
      'GET /api/v1/classwork/a1': () => jsonResponse({ id: 'a1', title: 'Cảm nhận ca dao', className: 'Ngữ văn 7A', content: 'Đề bài thử', dueAt: '2020-01-01T00:00:00Z', submission: null, submittedAt: null }),
      'PUT /api/v1/classwork/a1/submission': () => jsonResponse({ code: 'SUBMISSION_CLOSED', message: 'Đã hết hạn nộp bài nên em không nộp được nữa.' }, 409),
    });
    renderRoute('/classwork/a1');

    await userEvent.type(await screen.findByLabelText('Bài làm của em'), 'Bài của em');
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Đã hết hạn nộp bài');
    expect(screen.getByLabelText('Bài làm của em')).toHaveValue('Bài của em');
  });

  it('shows who has and has not submitted, with the submitted text on request', async () => {
    const due = '2020-01-01T00:00:00Z';
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/assignments': () => jsonResponse([{ ...work, dueAt: due, submissionCount: 1 }]),
      'GET /api/v1/teacher/classes/c1/assignments/a1/status': () => jsonResponse([
        { memberId: 'm1', displayName: 'Mèo Con', joinedAt: '2019-12-01T00:00:00Z', submittedAt: '2019-12-30T00:00:00Z', content: 'Bài làm của em.' },
        { memberId: 'm2', displayName: 'Cún Con', joinedAt: '2019-12-01T00:00:00Z', submittedAt: null, content: null },
        { memberId: 'm3', displayName: 'Thỏ Con', joinedAt: '2020-02-01T00:00:00Z', submittedAt: null, content: null },
      ]),
    });
    renderRoute('/teacher/classes/c1');

    await userEvent.click(await screen.findByRole('button', { name: 'Tình trạng nộp bài (1 đã nộp)' }));
    expect(await screen.findByRole('status')).toHaveTextContent('Đã nộp 1/3 học sinh');
    const table = screen.getByRole('table', { name: 'Tình trạng nộp bài của từng học sinh' });
    expect(within(screen.getByRole('row', { name: /Mèo Con/ })).getByText('Đã nộp')).toBeInTheDocument();
    expect(within(screen.getByRole('row', { name: /Cún Con/ })).getByText('Quá hạn')).toBeInTheDocument();
    expect(within(screen.getByRole('row', { name: /Thỏ Con/ })).getByText('Vào lớp sau hạn')).toBeInTheDocument();
    // Only a submitted text can be opened.
    expect(within(table).getAllByRole('button')).toHaveLength(1);
    expect(screen.queryByText('Bài làm của em.')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Xem bài làm của Mèo Con' }));
    expect(within(screen.getByRole('dialog', { name: 'Bài làm · Mèo Con' })).getByText('Bài làm của em.')).toBeInTheDocument();
    // The table keeps its size: the text is in the drawer, not in a row.
    expect(within(table).queryByText('Bài làm của em.')).not.toBeInTheDocument();
  });

  // T1-AC9: the edit form opens with the current values; saving sends PUT, closes the form and shows the reloaded values.
  it('edits handed-out work: the form opens prefilled and saving shows the reloaded values', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const due = new Date(2030, 0, 2, 8, 30).toISOString();
    let current = { ...work, dueAt: due };
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/assignments': () => jsonResponse([current]),
      'PUT /api/v1/teacher/classes/c1/assignments/a1': (_url, init) => {
        current = { ...current, ...JSON.parse(String(init.body)) };
        return jsonResponse(undefined, 204);
      },
    });
    renderRoute('/teacher/classes/c1');

    await userEvent.click(await screen.findByRole('button', { name: 'Sửa bài tập' }));
    expect(screen.getByLabelText('Tên bài tập')).toHaveValue('Cảm nhận ca dao');
    expect(screen.getByLabelText('Đề bài')).toHaveValue('Công cha như núi Thái Sơn');
    expect(screen.getByLabelText('Hạn nộp')).toHaveValue('2030-01-02T08:30');

    await userEvent.clear(screen.getByLabelText('Tên bài tập'));
    await userEvent.type(screen.getByLabelText('Tên bài tập'), 'Cảm nhận ca dao (đã sửa)');
    await userEvent.clear(screen.getByLabelText('Đề bài'));
    await userEvent.type(screen.getByLabelText('Đề bài'), 'Đọc lại và nêu cảm nhận về công cha.');
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }));

    expect(await screen.findByRole('heading', { name: 'Cảm nhận ca dao (đã sửa)' })).toBeInTheDocument();
    const put = calls.find((call) => call.init.method === 'PUT');
    expect(JSON.parse(String(put?.init.body))).toEqual({
      title: 'Cảm nhận ca dao (đã sửa)',
      content: 'Đọc lại và nêu cảm nhận về công cha.',
      dueAt: due,
    });
    expect(screen.queryByLabelText('Tên bài tập')).not.toBeInTheDocument();
    expect(screen.getByText('Đọc lại và nêu cảm nhận về công cha.')).toBeInTheDocument();
  });

  // T1-AC10: an untouched stored deadline is sent exactly as stored; clearing the field sends no dueAt.
  it('keeps the stored deadline unless it is changed or cleared', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    const stored = '2020-01-01T00:00:30.123456Z';
    const { calls } = mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/assignments': () => jsonResponse([{ ...work, dueAt: stored }]),
      'PUT /api/v1/teacher/classes/c1/assignments/a1': () => jsonResponse(undefined, 204),
    });
    const sent = () => calls
      .filter((call) => call.init.method === 'PUT')
      .map((call) => JSON.parse(String(call.init.body)));
    renderRoute('/teacher/classes/c1');

    await userEvent.click(await screen.findByRole('button', { name: 'Sửa bài tập' }));
    await userEvent.clear(screen.getByLabelText('Tên bài tập'));
    await userEvent.type(screen.getByLabelText('Tên bài tập'), 'Đổi tên, giữ hạn');
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }));
    await waitFor(() => expect(sent()).toHaveLength(1));
    expect(sent()[0].dueAt).toBe(stored);

    await userEvent.click(await screen.findByRole('button', { name: 'Sửa bài tập' }));
    fireEvent.change(screen.getByLabelText('Hạn nộp'), { target: { value: '' } });
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }));
    await waitFor(() => expect(sent()).toHaveLength(2));
    expect(sent()[1].dueAt ?? null).toBeNull();
  });

  // T1-AC11: a refused deadline keeps the form open with the typed values and shows the message in an alert.
  it('keeps the edit form open with the typed values when the deadline is refused', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/assignments': () => jsonResponse([work]),
      'PUT /api/v1/teacher/classes/c1/assignments/a1': () => jsonResponse({ code: 'DUE_IN_PAST', message: 'Hạn nộp phải ở sau thời điểm hiện tại.' }, 400),
    });
    renderRoute('/teacher/classes/c1');

    await userEvent.click(await screen.findByRole('button', { name: 'Sửa bài tập' }));
    await userEvent.clear(screen.getByLabelText('Tên bài tập'));
    await userEvent.type(screen.getByLabelText('Tên bài tập'), 'Đổi tên khi hạn đã qua');
    await userEvent.type(screen.getByLabelText('Hạn nộp'), '2020-01-02T08:30');
    await userEvent.click(screen.getByRole('button', { name: 'Lưu thay đổi' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Hạn nộp phải ở sau thời điểm hiện tại.');
    expect(screen.getByRole('button', { name: 'Đóng form sửa' })).toBeInTheDocument();
    expect(screen.getByLabelText('Tên bài tập')).toHaveValue('Đổi tên khi hạn đã qua');
    expect(screen.getByLabelText('Hạn nộp')).toHaveValue('2020-01-02T08:30');
  });

  // T1-AC12: the note about existing submissions is shown only when there are some.
  it.each([
    { submissionCount: 1, shown: true },
    { submissionCount: 0, shown: false },
  ])('shows the submission note in the edit form only when submissionCount is $submissionCount', async ({ submissionCount, shown }) => {
    document.cookie = 'XSRF-TOKEN=t; path=/';
    mockFetch({
      'GET /api/v1/me': () => jsonResponse(teacher),
      'GET /api/v1/teacher/classes': () => jsonResponse([classroom]),
      'GET /api/v1/teacher/classes/c1/assignments': () => jsonResponse([{ ...work, submissionCount }]),
    });
    renderRoute('/teacher/classes/c1');

    await userEvent.click(await screen.findByRole('button', { name: 'Sửa bài tập' }));
    const note = screen.queryByText(/Đã có 1 bài nộp\. Các bài này được giữ nguyên/);
    if (shown) {
      expect(note).toBeInTheDocument();
    } else {
      expect(note).not.toBeInTheDocument();
      expect(screen.queryByText(/Đã có \d+ bài nộp/)).not.toBeInTheDocument();
    }
  });
});
