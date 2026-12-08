import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { DraftImport } from '../../components/classwork/DraftImport';
import { GradingPlaceholder } from '../../components/classwork/GradingPlaceholder';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, TextArea, TextField } from '../../components/ui';
import { useTeacherClasses } from '../../features/classes/api';
import { useCreateClasswork, useDeleteClasswork, useSubmissions, useTeacherClasswork } from '../../features/classwork/api';
import { errorMessage } from '../../lib/api/client';
import type { TeacherClasswork } from '../../lib/api/types';
import { formatDateTime } from '../../lib/format';

function CreateForm({ classId }: { classId: string }) {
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

function WorkCard({ classId, work }: { classId: string; work: TeacherClasswork }) {
  const [open, setOpen] = useState(false);
  const remove = useDeleteClasswork(classId);

  return (
    <li>
      <Card>
        <h3 className="text-lg font-semibold text-gray-900">{work.title}</h3>
        <p className="text-sm text-gray-500">{work.dueAt ? `Hạn nộp ${formatDateTime(work.dueAt)}` : 'Không có hạn nộp'}</p>
        <p className="mt-3 max-h-40 overflow-y-auto whitespace-pre-wrap break-words text-sm text-gray-800">{work.content}</p>
        <div className="mt-3 flex flex-wrap gap-2">
          <Button variant="secondary" aria-expanded={open} onClick={() => setOpen((value) => !value)}>
            {open ? 'Ẩn bài nộp' : `Xem bài nộp (${work.submissionCount})`}
          </Button>
          <Button
            variant="ghost"
            className="text-rose-700"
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

export function TeacherClassworkPage() {
  const { classId = '' } = useParams();
  const classes = useTeacherClasses();
  const work = useTeacherClasswork(classId);
  const name = classes.data?.find((classroom) => classroom.id === classId)?.name;

  return (
    <div className="mx-auto flex max-w-3xl flex-col gap-4 px-4 py-6 sm:px-6">
      <Link to="/teacher/classes" className="text-sm font-medium text-accent-800 hover:underline">← Tất cả lớp</Link>
      <PageHeader title={name ? `Bài tập · ${name}` : 'Bài tập của lớp'} />
      {work.isPending && <LoadingBlock />}
      {work.isError && <QueryError error={work.error} onRetry={() => work.refetch()} />}
      {work.data && (
        <>
          <Card>
            <h2 className="mb-4 text-lg font-semibold">Giao bài mới</h2>
            <CreateForm classId={classId} />
          </Card>
          {work.data.length === 0 && <EmptyState title="Lớp chưa có bài tập nào" />}
          <ul className="flex flex-col gap-3">
            {work.data.map((item) => (
              <WorkCard key={item.id} classId={classId} work={item} />
            ))}
          </ul>
        </>
      )}
    </div>
  );
}
