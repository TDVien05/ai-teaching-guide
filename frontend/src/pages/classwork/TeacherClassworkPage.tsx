import { useState, type FormEvent } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { DraftImport } from '../../components/classwork/DraftImport';
import { GradingPlaceholder } from '../../components/classwork/GradingPlaceholder';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, SelectField, TextArea, TextField } from '../../components/ui';
import { useTeacherClasses } from '../../features/classes/api';
import { useCreateClasswork, useDeleteClasswork, useSubmissions, useTeacherClasswork } from '../../features/classwork/api';
import { errorMessage } from '../../lib/api/client';
import type { TeacherClasswork } from '../../lib/api/types';
import { formatDateTime } from '../../lib/format';

function CreateForm({ classId, onDone }: { classId: string; onDone?: () => void }) {
  const create = useCreateClasswork(classId);
  const [title, setTitle] = useState('');
  const [content, setContent] = useState('');
  const [due, setDue] = useState('');

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    // The picker gives local time; the server stores an instant.
    create.mutate({ title: title.trim(), content, dueAt: due ? new Date(due).toISOString() : undefined }, {
      onSuccess: () => {
        setTitle('');
        setContent('');
        setDue('');
        onDone?.();
      },
    });
  }

  return (
    <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
      <TextField label="Tên bài tập" value={title} maxLength={200} onChange={(e) => setTitle(e.target.value)} />
      <DraftImport onText={(text) => setContent((current) => (current.trim() ? `${current.trimEnd()}\n\n${text}` : text))} />
      <TextArea label="Đề bài" rows={8} value={content} maxLength={20000} onChange={(e) => setContent(e.target.value)} />
      <TextField label="Hạn nộp" type="datetime-local" hint="Để trống nếu không giới hạn." value={due} onChange={(e) => setDue(e.target.value)} />
      {create.isError && <Alert tone="error">{errorMessage(create.error)}</Alert>}
      <div>
        <Button type="submit" loading={create.isPending} disabled={!title.trim() || !content.trim()}>
          Giao bài
        </Button>
      </div>
    </form>
  );
}

function Submissions({ classId, id }: { classId: string; id: string }) {
  const submissions = useSubmissions(classId, id);
  if (submissions.isPending) return <LoadingBlock />;
  if (submissions.isError) return <QueryError error={submissions.error} onRetry={() => submissions.refetch()} />;
  if (submissions.data.length === 0) return <p className="mt-3 text-sm text-gray-500">Chưa có học sinh nào nộp bài.</p>;
  return (
    <ul className="mt-3 flex flex-col gap-3">
      {submissions.data.map((submission, index) => (
        // Names are not unique and submissions carry no id, so the position is part of the key.
        <li key={`${index}-${submission.submittedAt}`} className="rounded-2xl bg-fill p-3">
          <p className="text-sm font-semibold text-gray-900">
            {submission.displayName} <span className="font-normal text-gray-500">· nộp {formatDateTime(submission.submittedAt)}</span>
          </p>
          <p className="mt-2 whitespace-pre-wrap break-words text-sm text-gray-800">{submission.content}</p>
        </li>
      ))}
    </ul>
  );
}

type DueState = { label: string; className: string };

/** Status is always spelled out, never colour alone. */
function dueState(dueAt: string | null | undefined): DueState {
  if (!dueAt) return { label: 'Không có hạn', className: 'bg-fill text-gray-700' };
  if (new Date(dueAt).getTime() < Date.now()) return { label: 'Đã quá hạn', className: 'bg-[#ff9500]/12 text-[#8a4b00] dark:text-[#ffb340]' };
  return { label: 'Đang mở', className: 'bg-[#34c759]/15 text-[#1d6b34] dark:text-[#6fdc8c]' };
}

function WorkCard({ classId, work }: { classId: string; work: TeacherClasswork }) {
  const [open, setOpen] = useState(false);
  const [expanded, setExpanded] = useState(false);
  const remove = useDeleteClasswork(classId);
  const due = dueState(work.dueAt);
  const long = work.content.length > 280 || work.content.split('\n').length > 4;

  return (
    <li>
      <Card className="flex flex-col gap-4">
        <header className="flex flex-wrap items-start justify-between gap-x-3 gap-y-2">
          <div className="min-w-0 flex-1">
            <h3 className="break-words text-lg font-semibold leading-snug text-gray-900">{work.title}</h3>
            <p className="mt-1 text-sm text-gray-500">{work.dueAt ? `Hạn nộp ${formatDateTime(work.dueAt)}` : 'Không giới hạn thời gian nộp'}</p>
          </div>
          <span className={`shrink-0 rounded-full px-2.5 py-1 text-xs font-semibold ${due.className}`}>{due.label}</span>
        </header>

        <div>
          <p className={`max-w-prose whitespace-pre-wrap break-words text-sm leading-6 text-gray-800 ${expanded ? '' : 'line-clamp-3'}`}>{work.content}</p>
          {long && (
            <button type="button" aria-expanded={expanded} onClick={() => setExpanded((value) => !value)} className="mt-1 min-h-8 cursor-pointer text-sm font-medium text-accent-800 hover:underline">
              {expanded ? 'Thu gọn đề' : 'Xem toàn bộ đề'}
            </button>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2 border-t border-hairline pt-4">
          <Button variant="secondary" aria-expanded={open} onClick={() => setOpen((value) => !value)}>
            {open ? 'Ẩn bài nộp' : `Xem bài nộp (${work.submissionCount})`}
          </Button>
          <Button
            variant="ghost"
            className="ml-auto text-rose-700"
            loading={remove.isPending}
            onClick={() => {
              if (window.confirm(`Xóa bài tập “${work.title}”? Bài học sinh đã nộp cũng bị xóa.`)) remove.mutate(work.id);
            }}
          >
            Xóa bài tập
          </Button>
        </div>
        {remove.isError && <Alert tone="error">{errorMessage(remove.error)}</Alert>}
        {open && <Submissions classId={classId} id={work.id} />}
        <GradingPlaceholder title={work.title} />
      </Card>
    </li>
  );
}

/** Create form plus the class's assignments: shared by the per-class page and the Bài tập workspace section. */
function ClassworkPanel({ classId }: { classId: string }) {
  const work = useTeacherClasswork(classId);
  // The form is long, so it opens on demand; an empty class opens it straight away.
  const [formOpen, setFormOpen] = useState<boolean | null>(null);
  if (work.isPending) return <LoadingBlock />;
  if (work.isError) return <QueryError error={work.error} onRetry={() => work.refetch()} />;
  const showForm = formOpen ?? work.data.length === 0;
  const submissions = work.data.reduce((sum, item) => sum + item.submissionCount, 0);

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-sm text-gray-500">{work.data.length} bài tập · {submissions} bài nộp</p>
        <Button variant={showForm ? 'secondary' : 'primary'} aria-expanded={showForm} aria-controls="new-classwork" onClick={() => setFormOpen(!showForm)}>
          {showForm ? 'Đóng form' : 'Giao bài mới'}
        </Button>
      </div>
      {showForm && (
        <Card id="new-classwork">
          <h2 className="mb-4 text-lg font-semibold">Giao bài mới</h2>
          <CreateForm classId={classId} onDone={() => setFormOpen(false)} />
        </Card>
      )}
      {work.data.length === 0 && !showForm && <EmptyState title="Lớp chưa có bài tập nào" />}
      <ul className="flex flex-col gap-3">
        {work.data.map((item) => (
          <WorkCard key={item.id} classId={classId} work={item} />
        ))}
      </ul>
    </div>
  );
}

const PAGE = 'mx-auto flex max-w-4xl flex-col gap-6 px-4 py-6 sm:px-6 lg:px-8 lg:py-8';

/** Per-class route, kept so existing links keep working. */
export function TeacherClassworkPage() {
  const { classId = '' } = useParams();
  const classes = useTeacherClasses();
  const name = classes.data?.find((classroom) => classroom.id === classId)?.name;

  return (
    <div className={PAGE}>
      <Link to="/teacher/classes" className="text-sm font-medium text-accent-800 hover:underline">← Tất cả lớp</Link>
      <PageHeader title={name ? `Bài tập · ${name}` : 'Bài tập của lớp'} />
      <ClassworkPanel classId={classId} />
    </div>
  );
}

/** Bài tập section of the teacher workspace: pick a class, then manage its assignments. */
export function TeacherAssignmentsPage() {
  const classes = useTeacherClasses();
  const [params, setParams] = useSearchParams();
  const list = classes.data ?? [];
  const requested = params.get('class') ?? '';
  const classId = list.some((classroom) => classroom.id === requested) ? requested : (list[0]?.id ?? '');

  return (
    <div className={PAGE}>
      <PageHeader title="Bài tập" description="Giao bài, xem bài nộp của học sinh theo từng lớp." />
      {classes.isPending && <LoadingBlock />}
      {classes.isError && <QueryError error={classes.error} onRetry={() => classes.refetch()} />}
      {classes.data?.length === 0 && (
        <EmptyState title="Chưa có lớp nào" action={<Link to="/teacher/classes" className="text-sm font-medium text-accent-800 hover:underline">Đến trang Lớp học</Link>}>
          Hãy tạo lớp trước khi giao bài.
        </EmptyState>
      )}
      {list.length > 0 && (
        <>
          <div className="max-w-sm">
            <SelectField label="Lớp" value={classId} onChange={(e) => setParams({ class: e.target.value })}>
              {list.map((classroom) => (
                <option key={classroom.id} value={classroom.id}>{classroom.name}</option>
              ))}
            </SelectField>
          </div>
          <ClassworkPanel key={classId} classId={classId} />
        </>
      )}
    </div>
  );
}
