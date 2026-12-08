import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { Alert, Button, Card, TextField } from '../../components/ui';
import { AuthShell } from '../../components/auth/AuthShell';
import { useRegister } from '../../features/auth/api';
import { ApiError, errorMessage } from '../../lib/api/client';

/** Short sign-up: a username and a password. The nickname and grade are asked right after, on the profile step. */
export function RegisterPage() {
  const register = useRegister();
  const navigate = useNavigate();
  const [form, setForm] = useState({ username: '', password: '', guardianAcknowledged: false });
  const fieldErrors = register.error instanceof ApiError ? register.error.fieldErrors ?? {} : {};

  function update<K extends keyof typeof form>(key: K, value: (typeof form)[K]) {
    setForm((f) => ({ ...f, [key]: value }));
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    register.mutate(form, { onSuccess: () => navigate('/onboarding', { replace: true }) });
  }

  return (
    <AuthShell>
      <h1 className="mb-2 text-2xl font-semibold">Tạo tài khoản</h1>
      <p className="mb-6 text-sm text-gray-600">Chỉ cần tên đăng nhập và mật khẩu. Em không cần tên thật hay số điện thoại.</p>
      <Card>
        <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
          <TextField
            label="Tên đăng nhập"
            hint="3–32 ký tự: chữ không dấu, số, dấu chấm hoặc gạch dưới."
            autoComplete="username"
            value={form.username}
            maxLength={32}
            onChange={(e) => update('username', e.target.value)}
            error={fieldErrors.username}
            required
          />
          <TextField
            label="Mật khẩu"
            type="password"
            hint="Ít nhất 6 ký tự."
            autoComplete="new-password"
            value={form.password}
            onChange={(e) => update('password', e.target.value)}
            error={fieldErrors.password}
            required
          />

          <label className="flex items-start gap-3 rounded-2xl bg-fill px-4 py-3 text-[13px] leading-5 text-gray-700">
            <input
              type="checkbox"
              className="mt-0.5 h-4 w-4 shrink-0 accent-[var(--color-accent-700)]"
              checked={form.guardianAcknowledged}
              onChange={(e) => update('guardianAcknowledged', e.target.checked)}
            />
            <span>
              Em đã đọc thông báo này cùng bố mẹ hoặc người giám hộ:{' '}
              <Link to="/privacy" className="font-medium text-accent-800 hover:underline" target="_blank" rel="noopener">
                quyền riêng tư
              </Link>
              . Đề bài và tin nhắn được gửi tới dịch vụ AI bên thứ ba để tạo gợi ý.
            </span>
          </label>
          {fieldErrors.guardianAcknowledged && <p className="-mt-2 text-[13px] text-[#d70015]">{fieldErrors.guardianAcknowledged}</p>}

          {register.isError && <Alert tone="error">{errorMessage(register.error)}</Alert>}
          <Button type="submit" loading={register.isPending} disabled={!form.guardianAcknowledged}>
            Tạo tài khoản
          </Button>
        </form>
      </Card>
      <p className="mt-4 text-center text-sm text-gray-700">
        Đã có tài khoản?{' '}
        <Link to="/login" className="font-semibold text-accent-800 hover:underline">
          Đăng nhập
        </Link>
      </p>
    </AuthShell>
  );
}
