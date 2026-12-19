import { useState, type FormEvent } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { DraftImport } from '../../components/classwork/DraftImport';
import { GradingPlaceholder } from '../../components/classwork/GradingPlaceholder';
import { SubmissionStatusTable } from '../../components/classwork/SubmissionStatusTable';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, SelectField, TextArea, TextField } from '../../components/ui';
import { useTeacherClasses } from '../../features/classes/api';
import { useCreateClasswork, useDeleteClasswork, useTeacherClasswork } from '../../features/classwork/api';
import { errorMessage } from '../../lib/api/client';
import type { TeacherClasswork } from '../../lib/api/types';
import { formatDateTime } from '../../lib/format';

/** The inverse of `new Date(local).toISOString()`: an instant as the picker's local `YYYY-MM-DDTHH:mm`. */
function toLocalInput(iso: string) {
  const date = new Date(iso);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

/** Creates work, or edits `work` when given. */
function CreateForm({ classId, work, onDone }: { classId: string; work?: TeacherClasswork; onDone?: () => void }) {
  const create = useCreateClasswork(classId);
  const [title, setTitle] = useState(work?.title ?? '');
  const [content, setContent] = useState(work?.content ?? '');
  const initialDue = work?.dueAt ? toLocalInput(work.dueAt) : '';
  const [due, setDue] = useState(initialDue);

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    // The picker gives local time; the server stores an instant.
    // An untouched deadline is sent as stored: the field has no seconds, so rebuilding it would count as a change.
    const dueAt = due === initialDue ? (work?.dueAt ?? undefined) : due ? new Date(due).toISOString() : undefined;
    create.mutate({ id: work?.id, title: title.trim(), content, dueAt }, {
      onSuccess: () => {
        if (!work) {
          setTitle('');
          setContent('');
          setDue('');
        }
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
      {work && work.submissionCount > 0 && (
        <Alert tone="info">Đã có {work.submissionCount} bài nộp. Các bài này được giữ nguyên; học sinh không nhận thông báo khi bài tập thay đổi.</Alert>
      )}
      {create.isError && <Alert tone="error">{errorMessage(create.error)}</Alert>}
      <div>
        <Button type="submit" loading={create.isPending} disabled={!title.trim() || !content.trim()}>
          {work ? 'Lưu thay đổi' : 'Giao bài'}
        </Button>
      </div>
    </form>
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
  const [editing, setEditing] = useState(false);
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
            {open ? 'Ẩn tình trạng nộp bài' : `Tình trạng nộp bài (${work.submissionCount} đã nộp)`}
          </Button>
          <Button variant="secondary" aria-expanded={editing} onClick={() => setEditing((value) => !value)}>
            {editing ? 'Đóng form sửa' : 'Sửa bài tập'}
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
        {editing && <CreateForm classId={classId} work={work} onDone={() => setEditing(false)} />}
        {remove.isError && <Alert tone="error">{errorMessage(remove.error)}</Alert>}
        {open && <SubmissionStatusTable classId={classId} assignmentId={work.id} dueAt={work.dueAt ?? null} />}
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
