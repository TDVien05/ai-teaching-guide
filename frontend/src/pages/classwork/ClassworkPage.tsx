import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, TextArea } from '../../components/ui';
import { useClasswork, useClassworkDetail, useSubmitClasswork } from '../../features/classwork/api';
import { errorMessage } from '../../lib/api/client';
import type { Classwork } from '../../lib/api/types';
import { formatDateTime } from '../../lib/format';

function deadline(dueAt: string | null) {
  if (!dueAt) return 'Không có hạn nộp';
  return `${new Date(dueAt).getTime() < Date.now() ? 'Đã hết hạn' : 'Hạn nộp'} ${formatDateTime(dueAt)}`;
}

export function ClassworkListPage() {
  const work = useClasswork();
  return (
    <div className="mx-auto flex max-w-2xl flex-col gap-4">
      <PageHeader title="Bài tập lớp giao" description="Bài thầy cô giao cho các lớp em đang học." />
      {work.isPending && <LoadingBlock />}
      {work.isError && <QueryError error={work.error} onRetry={() => work.refetch()} />}
      {work.data?.length === 0 && (
        <EmptyState title="Chưa có bài tập nào">
          Em hãy <Link to="/classes" className="font-semibold text-accent-800 underline">tham gia lớp</Link> hoặc chờ thầy cô giao bài.
        </EmptyState>
      )}
      <ul className="flex flex-col gap-3">
        {work.data?.map((item) => (
          <li key={item.id}>
            <Link to={`/classwork/${item.id}`} className="block rounded-3xl focus-visible:ring-2 focus-visible:ring-accent-700">
              <Card>
                <h2 className="text-lg font-semibold text-gray-900">{item.title}</h2>
                <p className="mt-1 text-sm text-gray-600">{item.className} · {deadline(item.dueAt)}</p>
                <p className="mt-1 text-sm font-medium text-gray-800">
                  {item.submittedAt ? `Đã nộp ${formatDateTime(item.submittedAt)}` : 'Chưa nộp'}
                </p>
              </Card>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** The button stays usable after the deadline; the server decides and explains the refusal. */
function SubmissionForm({ work }: { work: Classwork }) {
  const submit = useSubmitClasswork(work.id);
  const [content, setContent] = useState(work.submission ?? '');

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    submit.mutate(content);
  }

  return (
    <form onSubmit={onSubmit} className="flex flex-col gap-3" noValidate>
      <TextArea label="Bài làm của em" rows={12} value={content} maxLength={20000} onChange={(e) => setContent(e.target.value)} />
      <p className="text-xs text-gray-500">Thầy cô của lớp sẽ đọc được bài em nộp. Em có thể nộp lại khi còn hạn.</p>
      {submit.isError && <Alert tone="error">{errorMessage(submit.error)}</Alert>}
      {submit.isSuccess && <Alert tone="success">Em đã nộp bài.</Alert>}
      {!submit.isSuccess && work.submittedAt && <p className="text-sm text-gray-600">Em đã nộp lúc {formatDateTime(work.submittedAt)}.</p>}
      <div>
        <Button type="submit" loading={submit.isPending} disabled={!content.trim()}>
          {work.submittedAt ? 'Nộp lại' : 'Nộp bài'}
        </Button>
      </div>
    </form>
  );
}

export function ClassworkDetailPage() {
  const { id = '' } = useParams();
  const work = useClassworkDetail(id);
  if (work.isPending) return <LoadingBlock />;
  if (work.isError) return <QueryError error={work.error} onRetry={() => work.refetch()} />;

  return (
    <div className="mx-auto flex max-w-2xl flex-col gap-4">
      <Link to="/classwork" className="text-sm font-medium text-accent-800 hover:underline">← Bài tập lớp giao</Link>
      <PageHeader title={work.data.title} description={`${work.data.className} · ${deadline(work.data.dueAt)}`} />
      <Card>
        <h2 className="mb-2 text-lg font-semibold">Đề bài</h2>
        <p className="whitespace-pre-wrap break-words text-[15px] leading-7 text-gray-900">{work.data.content}</p>
      </Card>
      <Card>
        <SubmissionForm key={work.data.id} work={work.data} />
      </Card>
    </div>
  );
}
