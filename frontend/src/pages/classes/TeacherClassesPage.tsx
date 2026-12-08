import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { QueryError } from '../../components/common/QueryError';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, TextField } from '../../components/ui';
import {
  useChangeClassPassword,
  useClassMembers,
  useCreateClass,
  useDeleteClass,
  useRemoveMember,
  useTeacherClasses,
} from '../../features/classes/api';
import { errorMessage } from '../../lib/api/client';
import type { TeacherClass } from '../../lib/api/types';
import { formatDate } from '../../lib/format';

const MIN_PASSWORD_CHARS = 6;

function CreateClassForm({ classIds }: { classIds: string[] }) {
  const create = useCreateClass();
  const [name, setName] = useState('');
  const [joinPassword, setJoinPassword] = useState('');

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    create.mutate({ name: name.trim(), joinPassword }, {
      onSuccess: () => {
        setName('');
        setJoinPassword('');
      },
    });
  }

  return (
    <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
      <TextField label="Tên lớp" value={name} maxLength={100} onChange={(e) => setName(e.target.value)} />
      <TextField
        label="Mật khẩu lớp"
        type="password"
        autoComplete="new-password"
        hint={`Ít nhất ${MIN_PASSWORD_CHARS} ký tự. Hệ thống không hiển thị lại mật khẩu, hãy ghi nhớ để gửi cho học sinh.`}
        value={joinPassword}
        maxLength={72}
        onChange={(e) => setJoinPassword(e.target.value)}
      />
      {create.isError && <Alert tone="error">{errorMessage(create.error)}</Alert>}
      {create.isSuccess && classIds.includes(create.data.id) && (
        <Alert tone="success">
          Đã tạo lớp “{create.data.name}”. Mã lớp: <strong className="font-mono">{create.data.joinCode}</strong>
        </Alert>
      )}
      <div>
        <Button type="submit" loading={create.isPending} disabled={!name.trim() || joinPassword.length < MIN_PASSWORD_CHARS}>
          Tạo lớp
        </Button>
      </div>
    </form>
  );
}

function Members({ classId }: { classId: string }) {
  const members = useClassMembers(classId);
  const remove = useRemoveMember(classId);
  if (members.isPending) return <LoadingBlock />;
  if (members.isError) return <QueryError error={members.error} onRetry={() => members.refetch()} />;
  if (members.data.length === 0) return <p className="mt-3 text-sm text-gray-500">Chưa có học sinh nào trong lớp.</p>;
  return (
    <>
      <ul className="mt-3 divide-y divide-hairline">
        {members.data.map((member) => (
          <li key={member.id} className="flex items-center gap-3 py-2 text-sm">
            <span className="min-w-0 flex-1 truncate text-gray-900">{member.displayName}</span>
            <span className="shrink-0 text-gray-500">Vào lớp {formatDate(member.joinedAt)}</span>
            <Button
              variant="ghost"
              className="text-rose-700"
              aria-label={`Xóa ${member.displayName} khỏi lớp`}
              disabled={remove.isPending}
              onClick={() => {
                if (window.confirm(`Xóa “${member.displayName}” khỏi lớp?`)) remove.mutate(member.id);
              }}
            >
              Xóa
            </Button>
          </li>
        ))}
      </ul>
      {remove.isError && <Alert tone="error">{errorMessage(remove.error)}</Alert>}
    </>
  );
}

function ChangePasswordForm({ classId }: { classId: string }) {
  const change = useChangeClassPassword(classId);
  const [password, setPassword] = useState('');

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    change.mutate(password, { onSuccess: () => setPassword('') });
  }

  return (
    <form onSubmit={onSubmit} className="mt-4 flex flex-col gap-3 border-t border-hairline pt-4" noValidate>
      <TextField
        label="Mật khẩu mới"
        type="password"
        autoComplete="new-password"
        hint={`Ít nhất ${MIN_PASSWORD_CHARS} ký tự. Học sinh đã ở trong lớp không bị ảnh hưởng.`}
        value={password}
        maxLength={72}
        onChange={(e) => setPassword(e.target.value)}
      />
      {change.isError && <Alert tone="error">{errorMessage(change.error)}</Alert>}
      {change.isSuccess && <Alert tone="success">Đã đổi mật khẩu lớp.</Alert>}
      <div>
        <Button type="submit" loading={change.isPending} disabled={password.length < MIN_PASSWORD_CHARS}>
          Lưu mật khẩu
        </Button>
      </div>
    </form>
  );
}

function ClassCard({ classroom }: { classroom: TeacherClass }) {
  const [open, setOpen] = useState(false);
  const [changingPassword, setChangingPassword] = useState(false);
  const remove = useDeleteClass();

  function onDelete() {
    if (window.confirm(`Xóa lớp “${classroom.name}”? Mọi học sinh sẽ bị đưa ra khỏi lớp, không khôi phục được.`)) {
      remove.mutate(classroom.id);
    }
  }

  return (
    <li>
      <Card>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            <h3 className="truncate text-lg font-semibold text-gray-900">{classroom.name}</h3>
            <p className="mt-1 text-sm text-gray-600">
              Mã lớp: <strong className="font-mono text-gray-900">{classroom.joinCode}</strong>
            </p>
            <p className="text-sm text-gray-500">{classroom.memberCount} học sinh</p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Link to={`/teacher/classes/${classroom.id}`} className="flex min-h-10 items-center rounded-full bg-accent-700 px-4 text-sm font-medium text-white transition hover:bg-accent-600">
              Bài tập
            </Link>
            <Button variant="secondary" aria-expanded={open} onClick={() => setOpen((value) => !value)}>
              {open ? 'Ẩn danh sách' : 'Xem danh sách'}
            </Button>
            <Button variant="secondary" aria-expanded={changingPassword} onClick={() => setChangingPassword((value) => !value)}>
              Đổi mật khẩu
            </Button>
            <Button variant="ghost" className="text-rose-700" loading={remove.isPending} onClick={onDelete}>
              Xóa lớp
            </Button>
          </div>
        </div>
        {remove.isError && <Alert tone="error">{errorMessage(remove.error)}</Alert>}
        {changingPassword && <ChangePasswordForm classId={classroom.id} />}
        {open && <Members classId={classroom.id} />}
      </Card>
    </li>
  );
}

export function TeacherClassesPage() {
  const classes = useTeacherClasses();
  return (
    <div className="mx-auto flex max-w-3xl flex-col gap-4 px-4 py-6 sm:px-6">
      <PageHeader title="Lớp học" description="Tạo lớp rồi gửi mã lớp và mật khẩu cho học sinh." />
      <Card>
        <h2 className="mb-4 text-lg font-semibold">Tạo lớp mới</h2>
        <CreateClassForm classIds={classes.data?.map((classroom) => classroom.id) ?? []} />
      </Card>
      {classes.isPending && <LoadingBlock />}
      {classes.isError && <QueryError error={classes.error} onRetry={() => classes.refetch()} />}
      {classes.data?.length === 0 && <EmptyState title="Chưa có lớp nào" />}
      {classes.data && classes.data.length > 0 && (
        <ul className="flex flex-col gap-3">
          {classes.data.map((classroom) => (
            <ClassCard key={classroom.id} classroom={classroom} />
          ))}
        </ul>
      )}
    </div>
  );
}
