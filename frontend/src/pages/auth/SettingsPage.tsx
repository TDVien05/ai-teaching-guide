import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { Alert, Button, Card, LoadingBlock, PageHeader, SelectField, TextField } from '../../components/ui';
import { useDeleteAccount, useMe, useUpdateProfile } from '../../features/auth/api';
import { useSystemStatus } from '../../features/statistics/api';
import { errorMessage } from '../../lib/api/client';
import type { Grade, User } from '../../lib/api/types';
import { GRADES } from '../../lib/constants';

function ProfileForm({ user }: { user: User }) {
  const update = useUpdateProfile();
  const [displayName, setDisplayName] = useState(user.displayName);
  const [grade, setGrade] = useState<Grade>(user.grade ?? 6);

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    update.mutate({ displayName, grade });
  }

  return (
    <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
      <TextField label="Tên đăng nhập" value={user.username} disabled />
      <TextField label="Bút danh" value={displayName} maxLength={50} onChange={(e) => setDisplayName(e.target.value)} />
      <SelectField label="Lớp" value={grade} onChange={(e) => setGrade(Number(e.target.value) as Grade)}>
        {GRADES.map((g) => (
          <option key={g} value={g}>
            Lớp {g}
          </option>
        ))}
      </SelectField>
      {update.isError && <Alert tone="error">{errorMessage(update.error)}</Alert>}
      {update.isSuccess && <Alert tone="success">Đã lưu thay đổi.</Alert>}
      <div>
        <Button type="submit" loading={update.isPending} disabled={!displayName.trim()}>
          Lưu
        </Button>
      </div>
    </form>
  );
}

function DeleteAccount() {
  const remove = useDeleteAccount();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [password, setPassword] = useState('');

  if (!open) {
    return (
      <Button variant="ghost" className="text-rose-700" onClick={() => setOpen(true)}>
        Xoá tài khoản và toàn bộ dữ liệu
      </Button>
    );
  }
  return (
    <form
      className="flex flex-col gap-3"
      onSubmit={(e) => {
        e.preventDefault();
        remove.mutate(password, { onSuccess: () => navigate('/login', { replace: true }) });
      }}
    >
      <Alert tone="warning">
        Mọi bài tập, lộ trình, tiến độ và tin nhắn của em sẽ bị xoá vĩnh viễn. Em nên hỏi ý kiến bố mẹ trước nhé.
      </Alert>
      <TextField
        label="Nhập mật khẩu để xác nhận"
        type="password"
        autoComplete="current-password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
      />
      {remove.isError && <Alert tone="error">{errorMessage(remove.error)}</Alert>}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="danger" loading={remove.isPending} disabled={!password}>
          Xoá vĩnh viễn
        </Button>
        <Button type="button" variant="secondary" onClick={() => setOpen(false)}>
          Huỷ
        </Button>
      </div>
    </form>
  );
}

export function SettingsPage() {
  const me = useMe();
  const status = useSystemStatus();
  if (me.isPending || !me.data) return <LoadingBlock />;

  return (
    <div className="mx-auto flex max-w-2xl flex-col gap-4">
      <PageHeader title="Cài đặt tài khoản" />
      <Card>
        <h2 className="mb-4 text-lg font-semibold">Hồ sơ</h2>
        <ProfileForm user={me.data} />
      </Card>
      <Card>
        <h2 className="text-lg font-semibold">Quyền riêng tư</h2>
        <p className="mt-2 text-sm text-gray-700">
          Đề bài em xác nhận, tin nhắn và những đoạn liên quan trong bài, tệp của em được gửi tới dịch vụ AI bên thứ ba để tạo
          gợi ý.{' '}
          <Link to="/privacy" className="font-semibold text-accent-800 underline">
            Đọc thông báo quyền riêng tư
          </Link>
          .
        </p>
        {status.data && (
          <p className="mt-2 text-xs text-gray-500">
            Trạng thái AI: {status.data.llmConfigured ? 'đã được cấu hình' : 'chưa được cấu hình'}.
          </p>
        )}
        <p className="mt-2 text-xs text-gray-500">Tính năng xuất dữ liệu sẽ có ở phiên bản sau.</p>
      </Card>
      <Card className="border-rose-200">
        <h2 className="mb-3 text-lg font-semibold">Xoá tài khoản</h2>
        <DeleteAccount />
      </Card>
    </div>
  );
}
