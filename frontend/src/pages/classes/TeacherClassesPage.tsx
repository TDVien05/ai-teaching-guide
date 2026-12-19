import { Search } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { Drawer } from '../../components/common/Drawer';
import { QueryError } from '../../components/common/QueryError';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, TextField, buttonVariants } from '../../components/ui';
import {
  useChangeClassPassword,
  useClassMembers,
  useCreateClass,
  useDeleteClass,
  useRemoveMember,
  useRenameClass,
  useTeacherClasses,
} from '../../features/classes/api';
import { errorMessage } from '../../lib/api/client';
import type { TeacherClass } from '../../lib/api/types';
import { fold, formatDate } from '../../lib/format';

const MIN_PASSWORD_CHARS = 6;
const PANEL_TITLES = { members: 'Danh sách học sinh', name: 'Đổi tên lớp', password: 'Đổi mật khẩu' } as const;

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
  if (members.data.length === 0) return <p className="text-sm text-gray-500">Chưa có học sinh nào trong lớp.</p>;
  return (
    <>
      <ul className="divide-y divide-hairline">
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

function RenameClassForm({ classroom }: { classroom: TeacherClass }) {
  const rename = useRenameClass(classroom.id);
  const [name, setName] = useState(classroom.name);
  const trimmed = name.trim();

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    rename.mutate(trimmed);
  }

  return (
    <form onSubmit={onSubmit} className="flex flex-col gap-3" noValidate>
      <TextField
        label="Tên lớp mới"
        hint="Nếu đã liên kết Google Calendar, các buổi đã đồng bộ sẽ được tạo lại với tên mới. Buổi nào chưa được thì bấm “Đồng bộ lại” ở trang Lịch dạy."
        value={name}
        maxLength={100}
        onChange={(e) => setName(e.target.value)}
      />
      {rename.isError && <Alert tone="error">{errorMessage(rename.error)}</Alert>}
      {rename.isSuccess && <Alert tone="success">Đã đổi tên lớp.</Alert>}
      <div>
        <Button type="submit" loading={rename.isPending} disabled={!trimmed || trimmed === classroom.name}>
          Lưu tên lớp
        </Button>
      </div>
    </form>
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
    <form onSubmit={onSubmit} className="flex flex-col gap-3" noValidate>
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
  const [panel, setPanel] = useState<'members' | 'name' | 'password' | null>(null);
  const remove = useDeleteClass();

  function onDelete() {
    if (window.confirm(`Xóa lớp “${classroom.name}”? Mọi học sinh sẽ bị đưa ra khỏi lớp, không khôi phục được.`)) {
      remove.mutate(classroom.id);
    }
  }

  return (
    <li>
      <Card>
        <div className="flex flex-col gap-4">
          <div className="min-w-0">
            <h3 className="truncate text-lg font-semibold text-gray-900">{classroom.name}</h3>
            <p className="mt-1 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-gray-600">
              <span>
                Mã lớp: <strong className="font-mono text-gray-900">{classroom.joinCode}</strong>
              </span>
              <span className="text-gray-500">{classroom.memberCount} học sinh</span>
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Link to={`/teacher/assignments?class=${classroom.id}`} className={buttonVariants()}>
              Bài tập
            </Link>
            <Button variant="secondary" aria-haspopup="dialog" onClick={() => setPanel('members')}>
              Xem danh sách
            </Button>
            <Button variant="secondary" aria-haspopup="dialog" onClick={() => setPanel('name')}>
              Đổi tên
            </Button>
            <Button variant="secondary" aria-haspopup="dialog" onClick={() => setPanel('password')}>
              Đổi mật khẩu
            </Button>
            <Button variant="ghost" className="ml-auto text-rose-700" loading={remove.isPending} onClick={onDelete}>
              Xóa lớp
            </Button>
          </div>
        </div>
        {remove.isError && <Alert tone="error">{errorMessage(remove.error)}</Alert>}
      </Card>
      {panel && (
        <Drawer title={`${PANEL_TITLES[panel]} · ${classroom.name}`} onClose={() => setPanel(null)}>
          {panel === 'members' && <Members classId={classroom.id} />}
          {panel === 'name' && <RenameClassForm classroom={classroom} />}
          {panel === 'password' && <ChangePasswordForm classId={classroom.id} />}
        </Drawer>
      )}
    </li>
  );
}

export function TeacherClassesPage() {
  const classes = useTeacherClasses();
  const [search, setSearch] = useState('');
  const query = fold(search.trim());
  const visible = (classes.data ?? []).filter((c) => fold(`${c.name} ${c.joinCode}`).includes(query));
  return (
    <div className="mx-auto flex max-w-6xl flex-col gap-6 px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
      <PageHeader title="Lớp học" description="Tạo lớp rồi gửi mã lớp và mật khẩu cho học sinh." />
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_30rem] lg:items-start">
        <aside className="lg:sticky lg:top-6">
          <Card>
            <h2 className="mb-4 text-lg font-semibold">Tạo lớp mới</h2>
            <CreateClassForm classIds={classes.data?.map((classroom) => classroom.id) ?? []} />
          </Card>
        </aside>
        <section aria-labelledby="class-list-title" className="flex min-w-0 flex-col gap-3">
          <h2 id="class-list-title" className="text-sm font-semibold uppercase tracking-wide text-gray-500">
            Lớp của tôi{classes.data ? ` (${classes.data.length})` : ''}
          </h2>
          {classes.isPending && <LoadingBlock />}
          {classes.isError && <QueryError error={classes.error} onRetry={() => classes.refetch()} />}
          {classes.data?.length === 0 && <EmptyState title="Chưa có lớp nào" />}
          {classes.data && classes.data.length > 0 && (
            <>
              <TextField label="Tìm lớp" type="search" start={<Search aria-hidden />} placeholder="Tên lớp hoặc mã lớp" value={search} onChange={(e) => setSearch(e.target.value)} />
              {visible.length === 0 && <p role="status" className="text-sm text-gray-500">Không tìm thấy lớp phù hợp.</p>}
              <ul className="flex flex-col gap-3">
                {visible.map((classroom) => (
                  <ClassCard key={classroom.id} classroom={classroom} />
                ))}
              </ul>
            </>
          )}
        </section>
      </div>
    </div>
  );
}
