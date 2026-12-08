import { useState, type FormEvent } from 'react';
import { QueryError } from '../../components/common/QueryError';
import { Alert, Button, Card, EmptyState, LoadingBlock, PageHeader, TextField } from '../../components/ui';
import { useJoinClass, useJoinedClasses, useLeaveClass } from '../../features/classes/api';
import { errorMessage } from '../../lib/api/client';
import { formatDate } from '../../lib/format';

function JoinClassForm({ classIds }: { classIds: string[] }) {
  const join = useJoinClass();
  const [code, setCode] = useState('');
  const [password, setPassword] = useState('');

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    join.mutate({ code: code.trim(), password }, {
      onSuccess: () => {
        setCode('');
        setPassword('');
      },
    });
  }

  return (
    <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
      <TextField label="Mã lớp" value={code} maxLength={20} autoComplete="off" onChange={(e) => setCode(e.target.value)} />
      <TextField label="Mật khẩu lớp" type="password" autoComplete="off" value={password} maxLength={72} onChange={(e) => setPassword(e.target.value)} />
      <p className="text-xs text-gray-500">Khi em vào lớp, thầy cô của lớp sẽ thấy bút danh, ngày em tham gia và bài em nộp cho lớp.</p>
      {join.isError && <Alert tone="error">{errorMessage(join.error)}</Alert>}
      {join.isSuccess && classIds.includes(join.data.id) && <Alert tone="success">Em đã ở trong lớp “{join.data.name}”.</Alert>}
      <div>
        <Button type="submit" loading={join.isPending} disabled={!code.trim() || !password}>
          Tham gia lớp
        </Button>
      </div>
    </form>
  );
}

export function ClassesPage() {
  const classes = useJoinedClasses();
  const leave = useLeaveClass();

  function onLeave(id: string, name: string) {
    if (window.confirm(`Em muốn rời lớp “${name}”? Muốn vào lại, em cần mã lớp và mật khẩu.`)) leave.mutate(id);
  }
  return (
    <div className="mx-auto flex max-w-2xl flex-col gap-4">
      <PageHeader title="Lớp học của em" description="Nhập mã lớp và mật khẩu thầy cô gửi cho em." />
      <Card>
        <h2 className="mb-4 text-lg font-semibold">Tham gia lớp mới</h2>
        <JoinClassForm classIds={classes.data?.map((classroom) => classroom.id) ?? []} />
      </Card>
      {classes.isPending && <LoadingBlock />}
      {classes.isError && <QueryError error={classes.error} onRetry={() => classes.refetch()} />}
      {classes.data?.length === 0 && <EmptyState title="Em chưa tham gia lớp nào" />}
      {leave.isError && <Alert tone="error">{errorMessage(leave.error)}</Alert>}
      {classes.data && classes.data.length > 0 && (
        <ul className="flex flex-col gap-3">
          {classes.data.map((classroom) => (
            <li key={classroom.id}>
              <Card className="flex flex-wrap items-center justify-between gap-3">
                <div className="min-w-0">
                  <h3 className="text-lg font-semibold text-gray-900">{classroom.name}</h3>
                  <p className="mt-1 text-sm text-gray-600">
                    {classroom.teacherName} · Em vào lớp ngày {formatDate(classroom.joinedAt)}
                  </p>
                </div>
                <Button variant="ghost" className="text-rose-700" disabled={leave.isPending} onClick={() => onLeave(classroom.id, classroom.name)}>
                  Rời lớp
                </Button>
              </Card>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
