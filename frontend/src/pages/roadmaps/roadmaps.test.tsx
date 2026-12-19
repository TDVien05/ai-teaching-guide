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

const range = (from: number, to: number) => Array.from({ length: to - from + 1 }, (_, i) => from + i);

/** Message n of the chat in time order. The body carries n, so the tests can read the order back from the screen. */
function chatMessage(n: number): ChatMessage {
  return {
    id: `m${n}`,
    sender: n % 2 === 1 ? 'STUDENT' : 'TUTOR',
    body: `Tin nhắn ${n}: công cha như núi Thái Sơn`,
    feedbackType: 'QUESTION',
    hintLevel: null,
    createdAt: new Date(Date.UTC(2026, 11, 19, 8) + n * 60_000).toISOString(),
  };
}

function chatHistory(count: number): ChatMessage[] {
  return range(1, count).map(chatMessage);
}

/** The server's rule: page 0 is the newest 50 messages, and the items inside a page run oldest → newest. */
function serverPage(all: ChatMessage[], page: number, size = 50) {
  const newestFirst = [...all].reverse();
  return {
    items: newestFirst.slice(page * size, (page + 1) * size).reverse(),
    page,
    size,
    totalItems: all.length,
    totalPages: Math.ceil(all.length / size),
  };
}

const pageNumber = (url: string) => Number(new URL(url, 'http://localhost').searchParams.get('page') ?? 0);
const SERVER_ERROR = { code: 'INTERNAL_ERROR', message: 'Máy chủ đang bận. Em thử lại sau nhé.' };

/** Opens the step page with a mutable state, so a test can change what the server holds or fails after a job. */
function renderStep(current: Step, messages: ChatMessage[] = []) {
  const state = {
    current,
    messages,
    /** While set, every older page (page 1 and up) waits for it. */
    hold: null as Promise<void> | null,
    failOlder: false,
    failReload: false,
  };
  const { calls } = mockFetch({
    'GET /api/v1/me': () => jsonResponse(student),
    [`GET /api/v1/assignments/${ASSIGNMENT}`]: () => jsonResponse(assignmentWith(state.current)),
    [`GET /api/v1/steps/${STEP}/messages`]: async (url) => {
      const page = pageNumber(url);
      if (page === 0 && state.failReload) return jsonResponse(SERVER_ERROR, 500);
      if (page > 0) {
        if (state.failOlder) return jsonResponse(SERVER_ERROR, 500);
        if (state.hold) await state.hold;
      }
      return jsonResponse(serverPage(state.messages, page));
    },
    [`POST /api/v1/steps/${STEP}/messages`]: () => {
      // The server saves the student's message as soon as it is sent.
      state.messages.push(chatMessage(state.messages.length + 1));
      return jsonResponse({ jobId: 'j1' }, 202);
    },
  });
  renderRoute(`/assignments/${ASSIGNMENT}/steps/${STEP}`);
  return { state, calls };
}

/** Holds every older page until the returned function is called. */
function holdOlderPages(state: { hold: Promise<void> | null }) {
  let release: () => void = () => {};
  state.hold = new Promise<void>((resolve) => {
    release = () => resolve();
  });
  return release;
}

/** The server saves the reply, then the job reports SUCCEEDED. */
function sendSucceeded(state: { messages: ChatMessage[] }) {
  state.messages.push(chatMessage(state.messages.length + 1));
  sendJob({ type: 'STEP_CHAT', jobId: 'j1', stepId: STEP, status: 'SUCCEEDED' });
}

/** The message numbers on screen, top to bottom, read from the bubbles. */
function shownNumbers(): number[] {
  return Array.from(document.querySelectorAll<HTMLElement>('li[data-message]')).map((li) =>
    Number(/Tin nhắn (\d+):/.exec(li.textContent ?? '')?.[1]));
}

function bubble(n: number) {
  return Array.from(document.querySelectorAll<HTMLElement>('li[data-message]')).find((li) =>
    li.textContent?.includes(`Tin nhắn ${n}:`));
}

const olderButton = () => screen.queryByRole('button', { name: 'Xem tin nhắn cũ hơn' });
/** The status line under the form; it is always mounted, so the tests can keep one reference to it. */
const statusLine = () => document.querySelector<HTMLElement>('form p[role="status"]');
const pageCalls = (calls: { url: string; init: RequestInit }[], page: number) =>
  calls.filter((call) => call.url.includes(`/steps/${STEP}/messages`) && (call.init.method ?? 'GET') === 'GET' && pageNumber(call.url) === page);

/** Types a question and presses Gửi; waits until the POST has been sent. */
async function sendQuestion(calls: { url: string; init: RequestInit }[]) {
  await userEvent.type(screen.getByRole('textbox', { name: 'Em đã thử làm thế nào?' }), 'Em chưa hiểu câu hỏi gợi mở');
  await userEvent.click(screen.getByRole('button', { name: 'Gửi' }));
  await waitFor(() => expect(hintCalls(calls)).toHaveLength(1));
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

describe('step chat history', () => {
  // S2-AC5: with 51 messages message 1 is hidden; the button shows it, and the list holds 1..51 once each, in order.
  it('loads the older messages with the button, once each and in order', async () => {
    const { calls } = renderStep(step(), chatHistory(51));
    await waitFor(() => expect(shownNumbers()).toEqual(range(2, 51)));
    expect(bubble(1)).toBeUndefined();

    await userEvent.click(await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' }));

    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 51)));
    expect(olderButton()).toBeNull();
    expect(pageCalls(calls, 1)).toHaveLength(1);
  });

  // S2-AC5: with 50 messages everything fits on the newest page, so there is no button.
  it('shows no button when all messages fit on the newest page', async () => {
    renderStep(step(), chatHistory(50));
    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 50)));
    expect(olderButton()).toBeNull();
  });

  // S2-AC6: after sending and SUCCEEDED, the student's message (51) and the reply (52) show and the button appears.
  it('shows the question and the reply after a long chat, and the button comes back', async () => {
    const { state, calls } = renderStep(step(), chatHistory(50));
    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 50)));
    await sendQuestion(calls);
    await waitFor(() => expect(shownNumbers()).toEqual(range(2, 51)));

    sendSucceeded(state);

    await waitFor(() => expect(shownNumbers()).toEqual(range(3, 52)));
    expect(bubble(51)).toHaveTextContent('Tin nhắn 51:');
    expect(bubble(52)).toHaveTextContent('Tin nhắn 52:');
    expect(olderButton()).not.toBeNull();
  });

  // S2-AC6: with two pages loaded, a send and its reply keep both pages on screen.
  it('keeps both loaded pages when a question and its reply arrive', async () => {
    const { state, calls } = renderStep(step(), chatHistory(101));
    await userEvent.click(await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' }));
    await waitFor(() => expect(shownNumbers()).toEqual(range(2, 101)));

    await sendQuestion(calls);
    await waitFor(() => expect(shownNumbers()).toEqual(range(3, 102)));
    sendSucceeded(state);

    await waitFor(() => expect(shownNumbers()).toEqual(range(4, 103)));
    expect(pageCalls(calls, 1).length).toBeGreaterThanOrEqual(2);
  });

  // S2-AC7: a message saved between two page requests moves into the next page; it is shown once.
  it('shows a message that appears on two pages only once', async () => {
    const { state } = renderStep(step(), chatHistory(60));
    await waitFor(() => expect(shownNumbers()).toEqual(range(11, 60)));
    // A new message shifts message 11 into page 1, so page 1 repeats it.
    state.messages.push(chatMessage(61));

    await userEvent.click(await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' }));

    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 60)));
  });

  // S2-AC8: a failed older page keeps the list and the error, the button keeps focus, and pressing it again loads the page.
  it('keeps the list and the focus when an older page fails, and loads it on the next press', async () => {
    const { state } = renderStep(step(), chatHistory(51));
    const button = await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' });
    state.failOlder = true;

    await userEvent.click(button);

    expect(await screen.findByRole('alert')).toHaveTextContent(SERVER_ERROR.message);
    expect(shownNumbers()).toEqual(range(2, 51));
    expect(button).toHaveFocus();

    state.failOlder = false;
    await userEvent.click(button);
    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 51)));
    expect(screen.queryByRole('alert')).toBeNull();
  });

  // S2-AC8: a failed reload after a reply keeps the list and says nothing about the reply; "Thử lại" loads the reply.
  it('keeps the list when the reload after a reply fails, and Thử lại shows the reply', async () => {
    const { state, calls } = renderStep(step(), chatHistory(50));
    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 50)));
    await sendQuestion(calls);
    await waitFor(() => expect(shownNumbers()).toEqual(range(2, 51)));
    state.failReload = true;

    sendSucceeded(state);

    expect(await screen.findByRole('button', { name: 'Thử lại' })).toBeInTheDocument();
    expect(shownNumbers()).toEqual(range(2, 51));
    expect(statusLine()?.textContent).toBe('');

    state.failReload = false;
    await userEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
    await waitFor(() => expect(shownNumbers()).toEqual(range(3, 52)));
  });

  // S2-AC9: while an older page loads, a second press sends no request.
  it('sends no second request while an older page is loading', async () => {
    const { state, calls } = renderStep(step(), chatHistory(51));
    const button = await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' });
    const release = holdOlderPages(state);

    await userEvent.click(button);
    await waitFor(() => expect(pageCalls(calls, 1)).toHaveLength(1));
    expect(button).toHaveAttribute('aria-disabled', 'true');
    await userEvent.click(button);

    release();
    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 51)));
    expect(pageCalls(calls, 1)).toHaveLength(1);
  });

  // S2-AC9: a SUCCEEDED event during an older-page load still shows the reply.
  it('shows the reply when it arrives during an older-page load', async () => {
    const { state, calls } = renderStep(step(), chatHistory(51));
    const button = await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' });
    const release = holdOlderPages(state);
    await userEvent.click(button);
    await waitFor(() => expect(pageCalls(calls, 1)).toHaveLength(1));

    sendSucceeded(state);

    await waitFor(() => expect(shownNumbers()).toEqual(range(3, 52)));
    release();
  });

  // S2-AC10: the list is in no live region; the status line is always mounted, shows the waiting text and then the reply,
  // and loading older messages does not change it.
  it('reads the status line without announcing the list or older loads', async () => {
    const { state, calls } = renderStep(step(), chatHistory(50));
    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 50)));
    const status = statusLine();
    expect(status?.textContent).toBe('');
    expect(bubble(1)?.closest('[aria-live]')).toBeNull();

    await sendQuestion(calls);
    await waitFor(() => expect(statusLine()?.textContent).toMatch(/Trợ giảng đang suy nghĩ/));
    expect(statusLine()).toBe(status);

    sendSucceeded(state);
    const replied = 'Trợ giảng đã trả lời. Em xem tin nhắn mới nhất ở phía trên nhé.';
    await waitFor(() => expect(statusLine()?.textContent).toBe(replied));
    await userEvent.click(await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' }));
    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 52)));
    expect(statusLine()?.textContent).toBe(replied);
  });

  // S2-AC11: after older messages load, the message that was first (2 of 51) has focus.
  it('moves focus to the message that was first when older messages load', async () => {
    renderStep(step(), chatHistory(51));
    await waitFor(() => expect(shownNumbers()).toEqual(range(2, 51)));

    await userEvent.click(await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' }));

    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 51)));
    expect(bubble(2)).toHaveFocus();
  });

  // S2-AC11: if the student moved to the text box during the load, focus stays there.
  it('leaves focus in the text box when the student moved there during the load', async () => {
    const { state } = renderStep(step(), chatHistory(51));
    const button = await screen.findByRole('button', { name: 'Xem tin nhắn cũ hơn' });
    const release = holdOlderPages(state);
    await userEvent.click(button);
    const box = screen.getByRole('textbox', { name: 'Em đã thử làm thế nào?' });
    await userEvent.click(box);

    release();

    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 51)));
    expect(box).toHaveFocus();
  });

  // S2-AC11: opening the step and a new reply move no focus to a message.
  it('moves no focus to a message on open or when a reply arrives', async () => {
    const { state, calls } = renderStep(step(), chatHistory(50));
    await waitFor(() => expect(shownNumbers()).toEqual(range(1, 50)));
    expect(document.activeElement?.closest('[data-message]')).toBeNull();

    await sendQuestion(calls);
    sendSucceeded(state);

    await waitFor(() => expect(shownNumbers()).toEqual(range(3, 52)));
    expect(document.activeElement?.closest('[data-message]')).toBeNull();
  });
});
