import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { QueryError } from '../components/QueryError';
import { StepStatusBadge } from '../components/StatusBadges';
import { Alert, Button, Card, EmptyState, LoadingBlock, TextArea } from '../components/ui';
import { useAssignment } from '../features/assignments/api';
import { useSendFeedback, useSendMessage, useStepMessages } from '../features/chat/api';
import { useUpdateStepProgress } from '../features/roadmaps/api';
import { errorMessage } from '../lib/api/client';
import type { ChatMessage } from '../lib/api/types';
import { formatDateTime } from '../lib/format';

function MessageBubble({ message }: { message: ChatMessage }) {
  const mine = message.sender === 'STUDENT';
  return (
    <li className={`flex ${mine ? 'justify-end' : 'justify-start'}`}>
      <div className={`max-w-[85%] rounded-2xl px-4 py-2 text-sm ${mine ? 'bg-teal-700 text-white' : 'bg-slate-100 text-slate-900'}`}>
        {/* Luôn render dạng text thuần — không render HTML từ AI hay học sinh. */}
        <p className="whitespace-pre-wrap">{message.body}</p>
        <p className={`mt-1 text-[11px] ${mine ? 'text-teal-100' : 'text-slate-500'}`}>
          {mine ? 'Em' : 'Trợ giảng'} · {formatDateTime(message.createdAt)}
        </p>
      </div>
    </li>
  );
}

export function StepPage() {
  const { id = '', stepId = '' } = useParams();
  const assignment = useAssignment(id);
  const messages = useStepMessages(stepId);
  const send = useSendMessage(stepId);
  const progress = useUpdateStepProgress(id);
  const feedback = useSendFeedback();
  const [draft, setDraft] = useState('');

  if (assignment.isPending) return <LoadingBlock />;
  if (assignment.isError) return <QueryError error={assignment.error} onRetry={() => assignment.refetch()} />;
  const step = assignment.data.roadmap?.steps.find((s) => s.id === stepId);
  if (!step) {
    return (
      <EmptyState
        title="Không tìm thấy bước này"
        action={
          <Link to={`/assignments/${id}`} className="font-semibold text-teal-800 underline">
            Quay lại lộ trình
          </Link>
        }
      />
    );
  }
  const completed = step.status === 'COMPLETED_BY_STUDENT';

  function submit(message: string, requestHint: boolean) {
    // Giữ nguyên bản nháp nếu gửi lỗi (ví dụ AI chưa cấu hình) để em không mất phần đã viết.
    send.mutate({ message, requestHint }, { onSuccess: () => setDraft('') });
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (draft.trim()) submit(draft.trim(), false);
  }

  return (
    <div className="flex flex-col gap-4">
      <Link to={`/assignments/${id}`} className="text-sm font-semibold text-teal-800 underline">
        ← Quay lại lộ trình
      </Link>

      <Card>
        <div className="flex flex-wrap items-start justify-between gap-2">
          <h1 className="text-xl font-bold">
            Bước {step.order}: {step.title}
          </h1>
          <StepStatusBadge status={step.status} />
        </div>
        <dl className="mt-4 grid gap-3 text-sm">
          <div>
            <dt className="font-semibold text-slate-800">Mục tiêu</dt>
            <dd className="text-slate-700">{step.objective}</dd>
          </div>
          <div>
            <dt className="font-semibold text-slate-800">Việc em cần làm</dt>
            <dd className="text-slate-700">{step.studentAction}</dd>
          </div>
          <div className="rounded-lg bg-teal-50 p-3">
            <dt className="font-semibold text-teal-900">Câu hỏi gợi mở</dt>
            <dd className="text-teal-900">{step.guidingQuestion}</dd>
          </div>
          <div>
            <dt className="font-semibold text-slate-800">Tự kiểm tra</dt>
            <dd className="text-slate-700">{step.selfCheck}</dd>
          </div>
        </dl>
        <div className="mt-4 flex flex-wrap gap-2">
          <Button
            variant={completed ? 'secondary' : 'primary'}
            loading={progress.isPending}
            onClick={() => progress.mutate({ stepId, status: completed ? 'IN_PROGRESS' : 'COMPLETED_BY_STUDENT' })}
          >
            {completed ? 'Đánh dấu là chưa xong' : 'Em đã hoàn thành bước này'}
          </Button>
          {step.status === 'NOT_STARTED' && (
            <Button variant="secondary" onClick={() => progress.mutate({ stepId, status: 'IN_PROGRESS' })}>
              Em bắt đầu làm
            </Button>
          )}
        </div>
        {progress.isError && (
          <div className="mt-3">
            <Alert tone="error">{errorMessage(progress.error)}</Alert>
          </div>
        )}
      </Card>

      <Card>
        <h2 className="text-lg font-semibold">Hỏi trợ giảng</h2>
        <p className="mt-1 text-xs text-slate-600">Trợ giảng sẽ gợi ý cách làm, không đưa đáp án.</p>
        <div className="mt-4" aria-live="polite">
          {messages.isPending ? (
            <LoadingBlock label="Đang tải hội thoại..." />
          ) : messages.isError ? (
            <QueryError error={messages.error} onRetry={() => messages.refetch()} />
          ) : messages.data.items.length === 0 ? (
            <p className="text-sm text-slate-600">Chưa có tin nhắn nào cho bước này.</p>
          ) : (
            <ul className="flex flex-col gap-2">
              {messages.data.items.map((m) => (
                <MessageBubble key={m.id} message={m} />
              ))}
            </ul>
          )}
        </div>

        <form onSubmit={onSubmit} className="mt-4 flex flex-col gap-3">
          <TextArea
            label="Em đã thử làm thế nào?"
            hint="Viết suy nghĩ hoặc phần em đã làm. Không cần ghi thông tin cá nhân."
            value={draft}
            maxLength={2000}
            onChange={(e) => setDraft(e.target.value)}
          />
          {send.isError && <Alert tone="error">{errorMessage(send.error)}</Alert>}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" loading={send.isPending} disabled={!draft.trim()}>
              Gửi
            </Button>
            <Button
              type="button"
              variant="secondary"
              disabled={send.isPending}
              onClick={() => submit(draft.trim() || 'Em cần thêm gợi ý cho bước này.', true)}
            >
              Gợi ý thêm
            </Button>
            <Button
              type="button"
              variant="ghost"
              disabled={send.isPending}
              onClick={() => submit('Mình chưa biết bắt đầu', false)}
            >
              Mình chưa biết bắt đầu
            </Button>
          </div>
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
            className="text-xs text-slate-600 underline"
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
