import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { jsonResponse, mockFetch, renderRoute } from '../../test/utils';
import type { ChatMessage, Step } from '../../lib/api/types';

const student = { id: 'u1', username: 'meocon', displayName: 'Mèo Con', role: 'STUDENT', grade: 7, hasEmail: false, profileComplete: true, createdAt: '2026-12-01T00:00:00Z' };
const ASSIGNMENT = 'a1';
const STEP = 's1';
const ASKED = 'Em cần thêm gợi ý cho bước này.';

/** Stands in for the browser's job stream; Layout registers its 'job' listener here. */
class FakeEventSource {
  static instances: FakeEventSource[] = [];
  listeners = new Map<string, EventListener>();

  constructor(readonly url: string) {
    FakeEventSource.instances.push(this);
  }

  addEventListener(type: string, listener: EventListener) {
    this.listeners.set(type, listener);
  }

  removeEventListener(type: string) {
    this.listeners.delete(type);
  }

  close() {}
}

/** Sends a job event over the stream the way the server does (the data is JSON text). */
function sendJob(payload: Record<string, unknown>) {
  const source = FakeEventSource.instances.at(-1);
  if (!source) throw new Error('the page did not open the job stream');
  act(() => {
    source.listeners.get('job')?.(new MessageEvent('job', { data: JSON.stringify(payload) }));
  });
}

function step(overrides: Partial<Step> = {}): Step {
  return {
    id: STEP, order: 1, title: 'Đọc kĩ hai câu ca dao', objective: 'Nhận ra hình ảnh được dùng',
    studentAction: 'Gạch chân hình ảnh trong bài', guidingQuestion: 'Hình ảnh nào gợi cho em suy nghĩ?',
    selfCheck: 'Em đã chỉ ra hình ảnh chưa?', status: 'NOT_STARTED', hintLevel: 0, hintsRequested: 0,
    completedAt: null, ...overrides,
  };
}

function assignmentWith(current: Step) {
  return {
    id: ASSIGNMENT, title: 'Cảm nhận ca dao', subject: 'Ngữ văn', grade: 7, inputType: 'TEXT', status: 'CONFIRMED',
    draftPromptText: 'Công cha như núi Thái Sơn', confirmedPromptText: 'Công cha như núi Thái Sơn', confirmedAt: '2026-12-01T00:00:00Z',
    createdAt: '2026-12-01T00:00:00Z', updatedAt: '2026-12-01T00:00:00Z',
    roadmap: { id: 'r1', schemaVersion: '1.0', topic: 'Cảm nhận ca dao', learningGoal: 'Biết nêu cảm nhận', version: 1, createdAt: '2026-12-01T00:00:00Z', steps: [current] },
  };
}

function messagePage(items: ChatMessage[]) {
  return { items, page: 0, size: 50, totalItems: items.length, totalPages: 1 };
}

/** Opens the step page with a mutable step, so a test can change what the server returns after a job. */
function renderStep(current: Step, messages: ChatMessage[] = []) {
  const state = { current, messages };
  const { calls } = mockFetch({
    'GET /api/v1/me': () => jsonResponse(student),
    [`GET /api/v1/assignments/${ASSIGNMENT}`]: () => jsonResponse(assignmentWith(state.current)),
    [`GET /api/v1/steps/${STEP}/messages`]: () => jsonResponse(messagePage(state.messages)),
    [`POST /api/v1/steps/${STEP}/messages`]: () => jsonResponse({ jobId: 'j1' }, 202),
  });
  renderRoute(`/assignments/${ASSIGNMENT}/steps/${STEP}`);
  return { state, calls };
}

const hintCalls = (calls: { url: string; init: RequestInit }[]) =>
  calls.filter((call) => call.url.endsWith(`/steps/${STEP}/messages`) && call.init.method === 'POST');

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=t; path=/';
  FakeEventSource.instances = [];
  vi.stubGlobal('EventSource', FakeEventSource);
});

describe('progressive hints on a step', () => {
  // S1-AC11: the button names the next level (capped at 3) and sends a hint request.
  it.each([
    [0, 'Gợi ý thêm (mức 1)'],
    [1, 'Gợi ý thêm (mức 2)'],
    [2, 'Gợi ý thêm (mức 3)'],
    [3, 'Gợi ý thêm (mức 3)'],
  ])('reads the next level when the stored level is %i', async (stored, label) => {
    const { calls } = renderStep(step({ hintLevel: stored }));
    const button = await screen.findByRole('button', { name: label });

    await userEvent.click(button);

    await waitFor(() => expect(hintCalls(calls)).toHaveLength(1));
    expect(JSON.parse(String(hintCalls(calls)[0].init.body))).toEqual({ message: ASKED, requestHint: true });
  });

  // S1-AC11: the count line is absent before any hint and reads the number received after it.
  it('shows the hints received only once there are some', async () => {
    renderStep(step({ hintLevel: 0, hintsRequested: 0 }));
    const button = await screen.findByRole('button', { name: 'Gợi ý thêm (mức 1)' });
    expect(screen.queryByText(/Em đã nhận/)).not.toBeInTheDocument();
    expect(button).toHaveAccessibleDescription(/Gợi ý có ba mức/);
  });

  it('counts the hints received on the step', async () => {
    renderStep(step({ hintLevel: 2, hintsRequested: 2 }));
    expect(await screen.findByText('Em đã nhận 2 gợi ý ở bước này.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Gợi ý thêm (mức 3)' })).toHaveAccessibleDescription(/Em đã nhận 2 gợi ý/);
  });

  // S1-AC12: a hint reply shows its level; a normal reply and the student's own bubble never do.
  it('labels only the tutor hint replies with their level', async () => {
    renderStep(step({ hintLevel: 2, hintsRequested: 2 }), [
      { id: 'm1', sender: 'STUDENT', body: 'Em chưa biết bắt đầu', feedbackType: 'HINT', hintLevel: 1, createdAt: '2026-12-19T08:00:00Z' },
      { id: 'm2', sender: 'TUTOR', body: 'Em thử đọc lại hai câu đầu nhé.', feedbackType: 'HINT', hintLevel: 2, createdAt: '2026-12-19T08:01:00Z' },
      { id: 'm3', sender: 'STUDENT', body: 'Em hiểu rồi ạ', feedbackType: 'QUESTION', hintLevel: null, createdAt: '2026-12-19T08:02:00Z' },
      { id: 'm4', sender: 'TUTOR', body: 'Em thử tìm từ nối nhé?', feedbackType: 'FEEDBACK', hintLevel: null, createdAt: '2026-12-19T08:03:00Z' },
    ]);

    const hintReply = await screen.findByText(/Trợ giảng · Gợi ý mức 2 ·/);
    expect(hintReply).toBeInTheDocument();
    const normalReply = screen.getByText(/^Trợ giảng · \d/);
    expect(normalReply.textContent).not.toMatch(/Gợi ý mức/);
    expect(screen.getAllByText(/^Em · /)).toHaveLength(2);
    expect(screen.getAllByText(/Gợi ý mức/)).toHaveLength(1);
  });

  // S1-AC13: a SUCCEEDED job reloads the step, so the button moves on from (mức 1) to (mức 2).
  it('moves the button to the next level when the hint job succeeds', async () => {
    const { state, calls } = renderStep(step({ hintLevel: 0 }));
    await userEvent.click(await screen.findByRole('button', { name: 'Gợi ý thêm (mức 1)' }));
    await waitFor(() => expect(hintCalls(calls)).toHaveLength(1));
    sendJob({ type: 'STEP_CHAT', jobId: 'j1', stepId: STEP, status: 'QUEUED' });
    state.current = step({ hintLevel: 1, hintsRequested: 1 });

    sendJob({ type: 'STEP_CHAT', jobId: 'j1', stepId: STEP, status: 'SUCCEEDED' });

    expect(await screen.findByRole('button', { name: 'Gợi ý thêm (mức 2)' })).toBeInTheDocument();
    expect(screen.getByText('Em đã nhận 1 gợi ý ở bước này.')).toBeInTheDocument();
  });

  // S1-AC13: a FAILED job keeps the old level and shows the error; the button works again.
  it('keeps the level and shows the error when the hint job fails', async () => {
    const { calls } = renderStep(step({ hintLevel: 0 }));
    await userEvent.click(await screen.findByRole('button', { name: 'Gợi ý thêm (mức 1)' }));
    await waitFor(() => expect(hintCalls(calls)).toHaveLength(1));

    sendJob({
      type: 'STEP_CHAT', jobId: 'j1', stepId: STEP, status: 'FAILED', code: 'AI_UNAVAILABLE',
      message: 'Trợ giảng đang gặp sự cố. Tin nhắn của em vẫn được giữ lại; em thử gửi lại nhé.',
    });

    expect(await screen.findByRole('alert')).toHaveTextContent('Trợ giảng đang gặp sự cố. Tin nhắn của em vẫn được giữ lại; em thử gửi lại nhé.');
    const button = screen.getByRole('button', { name: 'Gợi ý thêm (mức 1)' });
    expect(button).toHaveAttribute('aria-disabled', 'false');
    await userEvent.click(button);
    await waitFor(() => expect(hintCalls(calls)).toHaveLength(2));
  });

  // S1-AC13: while the hint is on its way the pressed button keeps focus, reports aria-disabled, and ignores clicks.
  it('keeps focus on the pressed hint button and sends nothing more while waiting', async () => {
    const { calls } = renderStep(step({ hintLevel: 0 }));
    const button = await screen.findByRole('button', { name: 'Gợi ý thêm (mức 1)' });

    await userEvent.click(button);
    await waitFor(() => expect(hintCalls(calls)).toHaveLength(1));
    expect(await screen.findByText(/Trợ giảng đang suy nghĩ/)).toBeInTheDocument();
    expect(button).toHaveAttribute('aria-disabled', 'true');
    expect(button).toHaveFocus();

    await userEvent.click(button);
    expect(hintCalls(calls)).toHaveLength(1);
    expect(button).toHaveFocus();
  });
});
