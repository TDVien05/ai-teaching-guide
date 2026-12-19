import { Circle, CircleCheck } from 'lucide';
import { ArrowLeft } from 'lucide-react';
import { MorphingIcon } from '../../components/motion/MorphingIcon';
import { useEffect, useLayoutEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { MarkdownContent } from '../../components/common/MarkdownContent';
import { StepStatusBadge } from '../../components/common/StatusBadges';
import { Alert, Button, Card, EmptyState, LoadingBlock, Spinner, TextArea, buttonVariants } from '../../components/ui';
import { useAssignment } from '../../features/assignments/api';
import { useSendFeedback, useSendMessage, useStepMessages } from '../../features/chat/api';
import { useUpdateStepProgress } from '../../features/roadmaps/api';
import { nextStep } from '../../features/roadmaps/nextStep';
import { errorMessage } from '../../lib/api/client';
import type { ChatMessage } from '../../lib/api/types';
import { formatDateTime } from '../../lib/format';

function MessageBubble({ message }: { message: ChatMessage }) {
  const mine = message.sender === 'STUDENT';
  return (
    <li tabIndex={-1} data-message data-mine={mine} className={`flex ${mine ? 'justify-end' : 'justify-start'}`}>
      <div className={`max-w-[85%] rounded-[22px] px-4 py-2.5 text-[15px] ${mine ? 'rounded-br-md bg-accent-700 text-white' : 'rounded-bl-md bg-surface text-gray-900 shadow-apple'}`}>
        {/* Always render as plain text; never render HTML from the AI or the student. */}
        {mine ? <p className="whitespace-pre-wrap">{message.body}</p> : <MarkdownContent content={message.body} />}
        <p className={`mt-1 text-[11px] ${mine ? 'text-white' : 'text-gray-600'}`}>
          {mine ? 'Em' : 'Trợ giảng'}{!mine && message.feedbackType === 'HINT' && message.hintLevel ? ` · Gợi ý mức ${message.hintLevel}` : ''} · {formatDateTime(message.createdAt)}
        </p>
      </div>
    </li>
  );
}

export function StepPage() {
  const { stepId = '' } = useParams();
  // The key starts every piece of state clean (draft, waiting job, errors, mutations) when the student moves to another step.
  return <StepPageBody key={stepId} />;
}

function StepPageBody() {
  const { id = '', stepId = '' } = useParams();
  const assignment = useAssignment(id);
  const messages = useStepMessages(stepId);
  const messageListRef = useRef<HTMLUListElement>(null);
  const items = messages.data ?? [];
  const firstBeforeOlder = useRef<Element | null>(null);
  const send = useSendMessage(stepId);
  const progress = useUpdateStepProgress(id);
  const feedback = useSendFeedback();
  const [draft, setDraft] = useState('');
  const [pendingJobId, setPendingJobId] = useState<string | null>(null);
  const [jobError, setJobError] = useState('');
  const [replied, setReplied] = useState(false);
  const completedJobs = useRef(new Set<string>());

  useEffect(() => {
    const listener = (event: Event) => {
      const job = (event as CustomEvent<{ type?: string; stepId?: string; jobId?: string; status?: string; message?: string; code?: string }>).detail;
      if (job.type !== 'STEP_CHAT' || job.stepId !== stepId) return;
      if (job.jobId) completedJobs.current.add(job.jobId);
      if (job.status === 'SUCCEEDED') {
        setPendingJobId(null);
        void messages.refetch().then((result) => { if (!result.isError) setReplied(true); });
      } else if (job.status === 'FAILED') {
        setPendingJobId(null);
        setJobError(job.message ?? 'Trợ giảng đang gặp sự cố.');
      }
    };
    window.addEventListener('study-guide-job', listener);
    return () => window.removeEventListener('study-guide-job', listener);
  }, [stepId, messages.refetch]);

  // After older messages load, move focus to the message that was first, so reading continues where it was.
  useLayoutEffect(() => {
    const first = firstBeforeOlder.current;
    if (!first || !messageListRef.current?.contains(first) || messageListRef.current.firstElementChild === first) return;
    firstBeforeOlder.current = null;
    const active = document.activeElement;
    if (active === document.body || active?.id === 'older-messages') (first as HTMLElement).focus();
  }, [items]);

  if (assignment.isPending) return <LoadingBlock />;
  // A failed reload keeps the page when data is already there.
  if (!assignment.data) return <QueryError error={assignment.error} onRetry={() => assignment.refetch()} />;
  const steps = assignment.data.roadmap?.steps ?? [];
  const step = steps.find((s) => s.id === stepId);
  if (!step) {
    return (
      <EmptyState
        title="Không tìm thấy bước này"
        action={
          <Link to={`/assignments/${id}`} className="font-semibold text-accent-800 underline">
            Quay lại lộ trình
          </Link>
        }
      />
    );
  }
  const completed = step.status === 'COMPLETED_BY_STUDENT';
  const doneCount = steps.filter((s) => s.status === 'COMPLETED_BY_STUDENT').length;
  const next = completed ? nextStep(steps, step.order) : undefined;
  const pressedStart = progress.isPending && !completed && progress.variables.status === 'IN_PROGRESS';
  const pressedDone = progress.isPending && !pressedStart;
  const draftWarning = completed && Boolean(draft.trim());

  function setStatus(status: 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED_BY_STUDENT') {
    if (progress.isPending) return;
    progress.mutate({ stepId, status }, {
      onSuccess: () => {
        // "Em bắt đầu làm" disappears: keep the student's place unless they moved on.
        const active = document.activeElement;
        if (status === 'IN_PROGRESS' && (active?.id === 'step-start' || active === document.body)) document.getElementById('step-done')?.focus();
      },
    });
  }

  function submit(message: string, requestHint: boolean) {
    if (send.isPending || pendingJobId) return;
    setJobError('');
    setReplied(false);
    send.mutate({ message, requestHint }, { onSuccess: ({ jobId }) => { setDraft(''); setPendingJobId(completedJobs.current.has(jobId) ? null : jobId); } });
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (draft.trim() && !send.isPending && !pendingJobId) submit(draft.trim(), false);
  }

  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-4">
      <Link to={`/assignments/${id}`} className="inline-flex min-h-11 items-center gap-2 self-start text-sm font-semibold text-accent-800 hover:underline">
        <ArrowLeft aria-hidden className="h-4 w-4" /> Quay lại lộ trình
      </Link>

      <Card>
        <div className="flex flex-wrap items-start justify-between gap-2">
          <h1 className="text-xl font-semibold">
            Bước {step.order}: {step.title}
          </h1>
          <StepStatusBadge status={step.status} />
        </div>
        <dl className="mt-4 grid gap-3 text-sm">
          <div>
            <dt className="font-semibold text-gray-800">Mục tiêu</dt>
            <dd className="text-gray-700">{step.objective}</dd>
          </div>
          <div>
            <dt className="font-semibold text-gray-800">Việc em cần làm</dt>
            <dd className="text-gray-700">{step.studentAction}</dd>
          </div>
          <div className="rounded-lg bg-accent-700/[0.07] p-4">
            <dt className="font-semibold text-accent-900">Câu hỏi gợi mở</dt>
            <dd className="text-accent-900">{step.guidingQuestion}</dd>
          </div>
          <div>
            <dt className="font-semibold text-gray-800">Tự kiểm tra</dt>
            <dd className="text-gray-700">{step.selfCheck}</dd>
          </div>
        </dl>
        <div className="mt-4 flex flex-wrap gap-2">
          <Button
            id="step-done"
            variant={completed ? 'secondary' : 'primary'}
            aria-disabled={progress.isPending}
            className={`aria-disabled:cursor-not-allowed aria-disabled:opacity-50${completed ? ' border-transparent bg-transparent shadow-none' : ''}`}
            onClick={() => setStatus(completed ? 'IN_PROGRESS' : 'COMPLETED_BY_STUDENT')}
          >
            {pressedDone ? <Spinner small /> : <MorphingIcon icon={completed ? CircleCheck : Circle} size={18} />}
            {completed ? 'Đánh dấu là chưa xong' : 'Em đã hoàn thành bước này'}
          </Button>
          {step.status === 'NOT_STARTED' && (
            <Button
              id="step-start"
              variant="secondary"
              aria-disabled={progress.isPending}
              className="aria-disabled:cursor-not-allowed aria-disabled:opacity-50"
              onClick={() => setStatus('IN_PROGRESS')}
            >
              {pressedStart && <Spinner small />}
              Em bắt đầu làm
            </Button>
          )}
        </div>
        {progress.isError && (
          <div className="mt-3">
            <Alert tone="error">{errorMessage(progress.error)}</Alert>
          </div>
        )}
        <p role="status" className="mt-3 text-sm text-gray-600">
          {doneCount === steps.length ? `Em đã đánh dấu xong cả ${steps.length} bước.` : `Em đã đánh dấu xong ${doneCount} trong ${steps.length} bước.`}
        </p>
        {draftWarning && (
          <p id="draft-warning" className="mt-3 text-sm text-gray-600">
            Em còn tin nhắn chưa gửi ở bước này. Nếu rời đi, phần đó sẽ mất.
          </p>
        )}
        {completed && (
          <Link
            to={next ? `/assignments/${id}/steps/${next.id}` : `/assignments/${id}`}
            state={{ focusHeading: true }}
            aria-describedby={draftWarning ? 'draft-warning' : undefined}
            className={buttonVariants({ variant: 'ghost', className: 'mt-3 w-full text-left sm:w-auto' })}
          >
            {next ? `Đến bước ${next.order}: ${next.title}` : 'Nhìn lại cả bài'}
          </Link>
        )}
      </Card>

      <Card>
        <h2 className="text-lg font-semibold">Hỏi trợ giảng</h2>
        <p className="mt-1 text-xs text-gray-600">Trợ giảng sẽ gợi ý cách làm, không đưa đáp án.</p>
        <div className="mt-4">
          {messages.isPending ? (
            <LoadingBlock label="Đang tải hội thoại..." />
          ) : !messages.data ? (
            <QueryError error={messages.error} onRetry={() => messages.refetch()} />
          ) : items.length === 0 ? (
            <p className="text-sm text-gray-600">Chưa có tin nhắn nào cho bước này.</p>
          ) : (
            <div className="flex flex-col gap-2">
              {messages.hasNextPage && (
                <div className="flex justify-center">
                  <Button
                    id="older-messages"
                    variant="ghost"
                    aria-disabled={messages.isFetching}
                    className="aria-disabled:cursor-not-allowed aria-disabled:opacity-50"
                    onClick={() => {
                      if (messages.isFetching) return;
                      firstBeforeOlder.current = messageListRef.current?.firstElementChild ?? null;
                      void messages.fetchNextPage();
                    }}
                  >
                    {messages.isFetchingNextPage && <Spinner small />}
                    Xem tin nhắn cũ hơn
                  </Button>
                </div>
              )}
              {messages.isFetchNextPageError && !messages.isFetching && <Alert tone="error">{errorMessage(messages.error)}</Alert>}
              <ul ref={messageListRef} className="flex flex-col gap-2">
                {items.map((m) => (
                  <MessageBubble key={m.id} message={m} />
                ))}
              </ul>
              {messages.isRefetchError && !messages.isFetching && <QueryError error={messages.error} onRetry={() => messages.refetch()} />}
            </div>
          )}
        </div>

        <form onSubmit={onSubmit} className="mt-4 flex flex-col gap-3">
          <TextArea
            label="Em đã thử làm thế nào?"
            hint="Viết suy nghĩ hoặc phần em đã làm. Không cần ghi thông tin cá nhân."
            value={draft}
            maxLength={2000}
            disabled={send.isPending || Boolean(pendingJobId)}
            onChange={(e) => setDraft(e.target.value)}
          />
          {(send.isError || jobError) && <Alert tone="error">{jobError || errorMessage(send.error)}</Alert>}
          <p role="status" className="flex items-center gap-2 text-sm text-gray-600 empty:-mt-3">
            {pendingJobId ? (
              <><Spinner small /> Trợ giảng đang suy nghĩ và soạn câu trả lời. Em có thể chuyển tab, câu trả lời sẽ tự cập nhật khi xong.</>
            ) : replied ? 'Trợ giảng đã trả lời. Em xem tin nhắn mới nhất ở phía trên nhé.' : null}
          </p>
          <div className="flex flex-wrap gap-2">
            <Button type="submit" loading={send.isPending} disabled={!draft.trim() || Boolean(pendingJobId)}>
              Gửi
            </Button>
            <Button
              type="button"
              variant="secondary"
              aria-disabled={send.isPending || Boolean(pendingJobId)}
              aria-describedby="hint-help"
              className="aria-disabled:cursor-not-allowed aria-disabled:opacity-50"
              onClick={() => submit(draft.trim() || 'Em cần thêm gợi ý cho bước này.', true)}
            >
              Gợi ý thêm (mức {Math.min(step.hintLevel + 1, 3)})
            </Button>
            <Button
              type="button"
              variant="ghost"
              disabled={send.isPending || Boolean(pendingJobId)}
              onClick={() => submit('Mình chưa biết bắt đầu', false)}
            >
              Mình chưa biết bắt đầu
            </Button>
          </div>
          <p id="hint-help" className="text-xs text-gray-600">
            Gợi ý có ba mức, mức sau nói rõ hơn về cách làm. Em cứ xin khi cần.
            {step.hintsRequested > 0 && <span> Em đã nhận {step.hintsRequested} gợi ý ở bước này.</span>}
          </p>
        </form>
      </Card>

      <div className="text-right">
        {feedback.isSuccess ? (
          <p role="status" className="text-sm text-emerald-800">
            {feedback.data.message}
          </p>
        ) : (
          <button
            type="button"
            className="text-xs text-gray-600 underline"
            disabled={feedback.isPending}
            onClick={() => feedback.mutate({ category: 'ANSWER_LEAK', assignmentId: id, stepId })}
          >
            Báo cáo: AI đã đưa đáp án
          </button>
        )}
        {feedback.isError && <p className="text-xs text-rose-700">{errorMessage(feedback.error)}</p>}
      </div>
    </div>
  );
}
