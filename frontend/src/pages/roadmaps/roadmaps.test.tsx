import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { jsonResponse, mockFetch, renderRoute } from '../../test/utils';
import type { ChatMessage, Step, StepStatus } from '../../lib/api/types';
import { assignmentKeys } from '../../features/assignments/api';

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

// ---- S3: next step and closing summary ----

const TITLES = ['Đọc kĩ bài ca dao', 'Tìm hình ảnh so sánh', 'Nêu cảm xúc chủ đạo', 'Viết lời cảm nhận ngắn'];
const DONE_AT = '2026-12-19T09:00:00Z';
const SAVE_FAILED = 'Máy chủ đang bận. Em thử lại sau nhé.';
const CHAT_FAILED = 'Trợ giảng đang bận. Em thử gửi lại sau nhé.';
const REPORT_SENT = 'Cảm ơn em đã báo cáo.';
const SELF_NOTE = '“Em đã hoàn thành” là do em tự đánh dấu, không phải AI chấm đúng/sai.';
const DRAFT_WARNING = 'Em còn tin nhắn chưa gửi ở bước này. Nếu rời đi, phần đó sẽ mất.';
const QUESTION_BOX = 'Em đã thử làm thế nào?';
const DRAFT = 'Em đang viết dở câu trả lời';
const REPLY = 'Em thử đọc lại hai câu đầu của bài ca dao nhé.';
const WAITING = /Trợ giảng đang suy nghĩ/;

type Calls = { url: string; init: RequestInit }[];

/** The plan the mock server holds. The handlers read it at call time, so a test can change, fail or hold it. */
type Plan = {
  steps: Step[];
  messages: Record<string, ChatMessage[]>;
  /** While set, the next save waits for it before the server changes anything. */
  patchGate: Promise<void> | null;
  /** The message the server refuses the next save with, or null. */
  patchFailure: string | null;
  /** Every assignment reload fails (the saved data stays in the cache). */
  failReload: boolean;
  /** Every chat send fails. */
  failChat: boolean;
};

/** Four steps in order. `done` lists the orders marked done; `hints` maps an order to the hints received there. */
function fourSteps(done: number[] = [], hints: Record<number, number> = {}): Step[] {
  return TITLES.map((title, index) => {
    const order = index + 1;
    const isDone = done.includes(order);
    const count = hints[order] ?? 0;
    return step({
      id: `s${order}`,
      order,
      title,
      status: isDone ? 'COMPLETED_BY_STUDENT' : 'NOT_STARTED',
      hintsRequested: count,
      hintLevel: Math.min(count, 3),
      completedAt: isDone ? DONE_AT : null,
    });
  });
}

function planOf(steps: Step[]) {
  const detail = assignmentWith(steps[0]);
  return { ...detail, roadmap: { ...detail.roadmap, steps } };
}

/** Opens a route with a roadmap of several steps; each step has its own messages and every PATCH changes its state. */
function renderPlan(path: string, steps: Step[], messages: Record<string, ChatMessage[]> = {}) {
  const plan: Plan = { steps, messages, patchGate: null, patchFailure: null, failReload: false, failChat: false };
  const handlers: Parameters<typeof mockFetch>[0] = {
    'GET /api/v1/me': () => jsonResponse(student),
    [`GET /api/v1/assignments/${ASSIGNMENT}`]: () =>
      plan.failReload ? jsonResponse(SERVER_ERROR, 500) : jsonResponse(planOf(plan.steps)),
    'POST /api/v1/feedback': () => jsonResponse({ id: 'f1', message: REPORT_SENT }, 201),
  };
  for (const s of steps) {
    handlers[`GET /api/v1/steps/${s.id}/messages`] = (url) => jsonResponse(serverPage(plan.messages[s.id] ?? [], pageNumber(url)));
    handlers[`POST /api/v1/steps/${s.id}/messages`] = () => {
      if (plan.failChat) return jsonResponse({ code: 'AI_UNAVAILABLE', message: CHAT_FAILED }, 500);
      return jsonResponse({ jobId: `job-${s.id}` }, 202);
    };
    handlers[`PATCH /api/v1/steps/${s.id}/progress`] = async (_url, init) => {
      const status = (JSON.parse(String(init.body)) as { status: StepStatus }).status;
      if (plan.patchGate) await plan.patchGate;
      if (plan.patchFailure) return jsonResponse({ code: 'STEP_UPDATE_FAILED', message: plan.patchFailure }, 500);
      const completedAt = status === 'COMPLETED_BY_STUDENT' ? DONE_AT : null;
      plan.steps = plan.steps.map((item) => (item.id === s.id ? { ...item, status, completedAt } : item));
      return jsonResponse({ stepId: s.id, status, completedAt, selfReported: status === 'COMPLETED_BY_STUDENT' });
    };
  }
  const { calls } = mockFetch(handlers);
  const { router, queryClient } = renderRoute(path);
  return { plan, calls, router, queryClient };
}

/** Holds the next save until the returned function is called. */
function holdSave(plan: Plan) {
  let release: () => void = () => {};
  plan.patchGate = new Promise<void>((resolve) => {
    release = () => resolve();
  });
  return () => {
    plan.patchGate = null;
    release();
  };
}

/** Lets pending fetches and their re-renders finish, so a late change would show up. */
const flush = () => act(() => new Promise<void>((resolve) => setTimeout(resolve, 0)));
const patchBodies = (calls: Calls) => calls.filter((c) => c.init.method === 'PATCH').map((c) => JSON.parse(String(c.init.body)));
const postCalls = (calls: Calls, stepId: string) =>
  calls.filter((c) => c.init.method === 'POST' && c.url.endsWith(`/steps/${stepId}/messages`));
const progressLine = () => screen.getByText(/^Em đã đánh dấu xong/);
const nextLink = () => screen.queryByRole('link', { name: /^Đến bước|^Nhìn lại cả bài$/ });
const chatStatus = () => document.querySelector<HTMLElement>('form p[role="status"]');
const stepLink = (stepId: string) => document.querySelector<HTMLAnchorElement>(`a[href="/assignments/${ASSIGNMENT}/steps/${stepId}"]`);
const stepHeading = (order: number) => screen.findByRole('heading', { level: 1, name: `Bước ${order}: ${TITLES[order - 1]}` });

describe('next step and closing summary', () => {
  // S3-AC2: with steps 1-4 open, marking step 2 done sends COMPLETED_BY_STUDENT, shows "1 trong 4" and links to step 3.
  it('marks a step done, shows the count and links to the next open step', async () => {
    const { calls } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps());
    await userEvent.click(await screen.findByRole('button', { name: 'Em đã hoàn thành bước này' }));

    expect(await screen.findByText('Em đã đánh dấu xong 1 trong 4 bước.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: `Đến bước 3: ${TITLES[2]}` })).toHaveAttribute('href', `/assignments/${ASSIGNMENT}/steps/s3`);
    expect(calls.filter((c) => c.init.method === 'PATCH').map((c) => c.url)).toEqual([`/api/v1/steps/s2/progress`]);
    expect(patchBodies(calls)).toEqual([{ status: 'COMPLETED_BY_STUDENT' }]);
  });

  // S3-AC2: if step 3 is already done, the link goes to step 4.
  it('links past a step that is already done', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps([3]));
    await userEvent.click(await screen.findByRole('button', { name: 'Em đã hoàn thành bước này' }));

    expect(await screen.findByText('Em đã đánh dấu xong 2 trong 4 bước.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: `Đến bước 4: ${TITLES[3]}` })).toHaveAttribute('href', `/assignments/${ASSIGNMENT}/steps/s4`);
  });

  // S3-AC3: with step 1 open and 2-3 done, marking step 4 done links to step 1.
  it('links back to the first open step when the last step is marked done', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}/steps/s4`, fourSteps([2, 3]));
    await userEvent.click(await screen.findByRole('button', { name: 'Em đã hoàn thành bước này' }));

    expect(await screen.findByText('Em đã đánh dấu xong 3 trong 4 bước.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: `Đến bước 1: ${TITLES[0]}` })).toHaveAttribute('href', `/assignments/${ASSIGNMENT}/steps/s1`);
  });

  // S3-AC4: opening a done step shows the count and the link, and sends no PATCH.
  it('shows the count and the next link on a done step without saving anything', async () => {
    const { calls } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps([2]));

    expect(await screen.findByText('Em đã đánh dấu xong 1 trong 4 bước.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: `Đến bước 3: ${TITLES[2]}` })).toBeInTheDocument();
    expect(patchBodies(calls)).toEqual([]);
  });

  // S3-AC4: opening an open step shows the count but no link.
  it('shows no link on an open step', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}/steps/s1`, fourSteps([2]));

    expect(await screen.findByText('Em đã đánh dấu xong 1 trong 4 bước.')).toBeInTheDocument();
    expect(nextLink()).toBeNull();
  });

  // S3-AC5: marking the last open step done shows "cả 4 bước" and "Nhìn lại cả bài", which opens the roadmap
  // summary with focus on its heading.
  it('closes the work on the last step, and the link opens the summary with focus on the heading', async () => {
    const { router } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s4`, fourSteps([1, 2, 3]));
    await userEvent.click(await screen.findByRole('button', { name: 'Em đã hoàn thành bước này' }));

    expect(await screen.findByText('Em đã đánh dấu xong cả 4 bước.')).toBeInTheDocument();
    const closing = screen.getByRole('link', { name: 'Nhìn lại cả bài' });
    expect(closing).toHaveAttribute('href', `/assignments/${ASSIGNMENT}`);
    await userEvent.click(closing);

    expect(await screen.findByRole('heading', { level: 2, name: 'Nhìn lại bài làm' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/assignments/${ASSIGNMENT}`);
    await waitFor(() => expect(screen.getByRole('heading', { level: 1, name: 'Cảm nhận ca dao' })).toHaveFocus());
  });

  // S3-AC6: un-marking sends IN_PROGRESS, removes the link and lowers the count in the same status element.
  it('un-marks a done step, removes its link and lowers the count in the same line', async () => {
    const { calls } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps([2]));
    const line = await screen.findByText('Em đã đánh dấu xong 1 trong 4 bước.');
    expect(nextLink()).not.toBeNull();

    await userEvent.click(screen.getByRole('button', { name: 'Đánh dấu là chưa xong' }));

    await waitFor(() => expect(line).toHaveTextContent('Em đã đánh dấu xong 0 trong 4 bước.'));
    expect(progressLine()).toBe(line);
    expect(nextLink()).toBeNull();
    expect(patchBodies(calls)).toEqual([{ status: 'IN_PROGRESS' }]);
  });

  // S3-AC7: a failed PATCH shows the server's message and no link; the next press works.
  it('shows the server message and no link when saving fails, and the next press works', async () => {
    const { plan, calls } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps());
    plan.patchFailure = SAVE_FAILED;
    await userEvent.click(await screen.findByRole('button', { name: 'Em đã hoàn thành bước này' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(SAVE_FAILED);
    expect(screen.getByText('Em đã đánh dấu xong 0 trong 4 bước.')).toBeInTheDocument();
    expect(nextLink()).toBeNull();

    plan.patchFailure = null;
    await userEvent.click(screen.getByRole('button', { name: 'Em đã hoàn thành bước này' }));

    expect(await screen.findByText('Em đã đánh dấu xong 1 trong 4 bước.')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.getByRole('link', { name: `Đến bước 3: ${TITLES[2]}` })).toBeInTheDocument();
    expect(patchBodies(calls)).toHaveLength(2);
  });

  // S3-AC7: a save that succeeds before a failed reload still shows the step as done, with its link.
  it('shows the saved step with its link when the reload after saving fails', async () => {
    const { plan, queryClient } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps());
    const button = await screen.findByRole('button', { name: 'Em đã hoàn thành bước này' });
    plan.failReload = true;

    await userEvent.click(button);

    await waitFor(() => expect(queryClient.getQueryState(assignmentKeys.detail(ASSIGNMENT))?.status).toBe('error'));
    expect(screen.getByText('Em đã đánh dấu xong 1 trong 4 bước.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: `Đến bước 3: ${TITLES[2]}` })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Đánh dấu là chưa xong' })).toBeInTheDocument();
    expect(await stepHeading(2)).toBeInTheDocument();
  });

  // S3-AC8: while saving, the pressed button is aria-disabled and keeps focus; a second press sends nothing;
  // after success it keeps focus and Tab goes to the link.
  it('keeps the pressed button focused and sends one save while it waits', async () => {
    const { plan, calls } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps());
    const button = await screen.findByRole('button', { name: 'Em đã hoàn thành bước này' });
    const release = holdSave(plan);

    await userEvent.click(button);
    await waitFor(() => expect(button).toHaveAttribute('aria-disabled', 'true'));
    expect(button).toHaveFocus();
    await userEvent.click(button);
    expect(patchBodies(calls)).toHaveLength(1);
    expect(button).toHaveFocus();

    release();
    expect(await screen.findByText('Em đã đánh dấu xong 1 trong 4 bước.')).toBeInTheDocument();
    expect(button).toHaveFocus();
    await userEvent.tab();
    expect(screen.getByRole('link', { name: `Đến bước 3: ${TITLES[2]}` })).toHaveFocus();
  });

  // S3-AC8: after "Em bắt đầu làm", focus moves to "Em đã hoàn thành bước này".
  it('moves focus from the start button to the done button once the step starts', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps());
    await userEvent.click(await screen.findByRole('button', { name: 'Em bắt đầu làm' }));

    await waitFor(() => expect(screen.queryByRole('button', { name: 'Em bắt đầu làm' })).toBeNull());
    expect(screen.getByRole('button', { name: 'Em đã hoàn thành bước này' })).toHaveFocus();
  });

  // S3-AC9: following the link with a typed draft, a chat error and a sent report shows an empty text box and neither
  // message on the next step. The warning describes the link only while the draft is not empty.
  it('clears the draft, the chat error and the report when the student follows the link', async () => {
    const { plan } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s1`, fourSteps([1]));
    plan.failChat = true;
    const box = await screen.findByRole('textbox', { name: QUESTION_BOX });
    const link = screen.getByRole('link', { name: `Đến bước 2: ${TITLES[1]}` });
    expect(link).not.toHaveAccessibleDescription();

    await userEvent.type(box, DRAFT);
    expect(link).toHaveAccessibleDescription(DRAFT_WARNING);
    await userEvent.clear(box);
    expect(link).not.toHaveAccessibleDescription();
    await userEvent.type(box, DRAFT);
    expect(link).toHaveAccessibleDescription(DRAFT_WARNING);

    await userEvent.click(screen.getByRole('button', { name: 'Gửi' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(CHAT_FAILED);
    await userEvent.click(screen.getByRole('button', { name: 'Báo cáo: AI đã đưa đáp án' }));
    expect(await screen.findByText(REPORT_SENT)).toBeInTheDocument();

    await userEvent.click(link);

    await stepHeading(2);
    expect(screen.getByRole('textbox', { name: QUESTION_BOX })).toHaveValue('');
    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.queryByText(CHAT_FAILED)).toBeNull();
    expect(screen.queryByText(REPORT_SENT)).toBeNull();
  });

  // S3-AC10: leaving while a reply is pending lets the next step send at once; a SUCCEEDED for the old step does not
  // change its status line; going back shows the saved reply.
  it('lets the next step send at once, ignores the old reply and shows the saved reply on return', async () => {
    const { plan, calls, router } = renderPlan(`/assignments/${ASSIGNMENT}/steps/s1`, fourSteps([1]));
    await userEvent.type(await screen.findByRole('textbox', { name: QUESTION_BOX }), DRAFT);
    await userEvent.click(screen.getByRole('button', { name: 'Gửi' }));
    expect(await screen.findByText(WAITING)).toBeInTheDocument();

    await userEvent.click(screen.getByRole('link', { name: `Đến bước 2: ${TITLES[1]}` }));
    await stepHeading(2);
    const nextBox = screen.getByRole('textbox', { name: QUESTION_BOX });
    expect(nextBox).toBeEnabled();
    expect(chatStatus()?.textContent).toBe('');

    await userEvent.type(nextBox, DRAFT);
    await userEvent.click(screen.getByRole('button', { name: 'Gửi' }));
    await waitFor(() => expect(postCalls(calls, 's2')).toHaveLength(1));
    expect(chatStatus()).toHaveTextContent(WAITING);

    // The server saves the reply to step 1, and its job reports SUCCEEDED while step 2 is on screen.
    plan.messages.s1 = [{ id: 'r1', sender: 'TUTOR', body: REPLY, feedbackType: 'FEEDBACK', hintLevel: null, createdAt: DONE_AT }];
    sendJob({ type: 'STEP_CHAT', jobId: 'job-s1', stepId: 's1', status: 'SUCCEEDED' });
    await flush();
    expect(chatStatus()).toHaveTextContent(WAITING);
    expect(chatStatus()).not.toHaveTextContent('Trợ giảng đã trả lời');

    await userEvent.click(screen.getByRole('link', { name: 'Quay lại lộ trình' }));
    await userEvent.click(await waitFor(() => {
      const link = stepLink('s1');
      expect(link).not.toBeNull();
      return link as HTMLElement;
    }));
    expect(await screen.findByText(REPLY)).toBeInTheDocument();
    expect(chatStatus()?.textContent).toBe('');
    expect(router.state.location.pathname).toBe(`/assignments/${ASSIGNMENT}/steps/s1`);
  });

  // S3-AC11: after the link, the new heading has focus and <main>, scrolled before, is back at the top.
  it('focuses the new heading after the link and puts main back at the top', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}/steps/s1`, fourSteps([1]));
    const link = await screen.findByRole('link', { name: `Đến bước 2: ${TITLES[1]}` });
    const main = document.querySelector<HTMLElement>('main');
    if (!main) throw new Error('the page has no <main>');
    main.scrollTop = 300;
    expect(main.scrollTop).toBe(300);

    await userEvent.click(link);

    const heading = await stepHeading(2);
    await waitFor(() => expect(heading).toHaveFocus());
    expect(main.scrollTop).toBe(0);
  });

  // S3-AC11: a first open of a step does not move focus to its heading.
  it('does not focus the heading on a first open', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}/steps/s2`, fourSteps([1]));

    expect(await stepHeading(2)).not.toHaveFocus();
  });

  // S3-AC11: a link from the roadmap list does not focus the heading of the step it opens.
  it('does not focus the heading when a roadmap list link opens a step', async () => {
    const { router } = renderPlan(`/assignments/${ASSIGNMENT}`, fourSteps([1]));
    // Step 3 is the only list link to it; the next-step link points to step 2.
    await userEvent.click(await waitFor(() => {
      const link = stepLink('s3');
      expect(link).not.toBeNull();
      return link as HTMLElement;
    }));

    await waitFor(() => expect(router.state.location.pathname).toBe(`/assignments/${ASSIGNMENT}/steps/s3`));
    expect(await stepHeading(3)).not.toHaveFocus();
  });

  // S3-AC12: the roadmap with open steps links to the first open step and has no summary.
  it('links to the first open step on the roadmap and shows no summary while work is left', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}`, fourSteps([2]));

    expect(await screen.findByRole('link', { name: `Đến bước 1: ${TITLES[0]}` })).toHaveAttribute('href', `/assignments/${ASSIGNMENT}/steps/s1`);
    expect(screen.queryByRole('heading', { name: 'Nhìn lại bài làm' })).toBeNull();
    expect(screen.getAllByText(SELF_NOTE)).toHaveLength(1);
  });

  // S3-AC12: with all done the roadmap shows the summary and no step link; the hints read per step.
  it('shows the closing summary with the hints per step when all steps are done', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}`, fourSteps([1, 2, 3, 4], { 2: 2, 3: 1 }));

    expect(await screen.findByRole('heading', { level: 2, name: 'Nhìn lại bài làm' })).toBeInTheDocument();
    expect(screen.getByText('Em đã nhận 3 gợi ý: Bước 2 (2 gợi ý), Bước 3 (1 gợi ý).')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Đến bước/ })).toBeNull();
    expect(screen.getAllByText(SELF_NOTE)).toHaveLength(1);
  });

  // S3-AC12: with all done and no hints, the summary has no hint sentence.
  it('shows the closing summary without a hint sentence when no hints were asked', async () => {
    renderPlan(`/assignments/${ASSIGNMENT}`, fourSteps([1, 2, 3, 4]));

    expect(await screen.findByRole('heading', { level: 2, name: 'Nhìn lại bài làm' })).toBeInTheDocument();
    expect(screen.queryByText(/Em đã nhận/)).toBeNull();
    expect(screen.getAllByText(SELF_NOTE)).toHaveLength(1);
  });
});
