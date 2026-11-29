import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { Alert, Button, Card, SelectField, TextField } from '../components/ui';
import { AuthShell } from '../components/AuthShell';
import { useRegister } from '../features/auth/api';
import { ApiError, errorMessage } from '../lib/api/client';
import type { Grade } from '../lib/api/types';
import { GRADES } from '../lib/constants';

export function RegisterPage() {
  const register = useRegister();
  const navigate = useNavigate();
  const [form, setForm] = useState({
    displayName: '',
    username: '',
    password: '',
    grade: 6 as Grade,
    email: '',
    guardianAcknowledged: false,
  });
  const fieldErrors = register.error instanceof ApiError ? register.error.fieldErrors ?? {} : {};

  function update<K extends keyof typeof form>(key: K, value: (typeof form)[K]) {
    setForm((f) => ({ ...f, [key]: value }));
  }

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    register.mutate(form, { onSuccess: () => navigate('/', { replace: true }) });
  }

  return (
    <AuthShell>
      <h1 className="mb-2 text-2xl font-bold">Tạo tài khoản</h1>
      <p className="mb-6 text-sm text-slate-600">
        Em chỉ cần một bút danh, không cần tên thật, số điện thoại hay tên trường.
      </p>
      <Card>
        <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
          <TextField
            label="Bút danh"
            hint="Tên hiển thị trong ứng dụng, ví dụ: Mèo Con. Không nên dùng tên thật."
            value={form.displayName}
            maxLength={50}
            onChange={(e) => update('displayName', e.target.value)}
            error={fieldErrors.displayName}
            required
          />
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
            hint="Ít nhất 8 ký tự. Đừng chia sẻ mật khẩu cho bạn bè."
            autoComplete="new-password"
            value={form.password}
            onChange={(e) => update('password', e.target.value)}
            error={fieldErrors.password}
            required
          />
          <SelectField
            label="Em đang học lớp"
            value={form.grade}
            onChange={(e) => update('grade', Number(e.target.value) as Grade)}
            error={fieldErrors.grade}
          >
            {GRADES.map((g) => (
              <option key={g} value={g}>
                Lớp {g}
              </option>
            ))}
          </SelectField>
          <TextField
            label="Email (không bắt buộc)"
            type="email"
            hint="Có thể bỏ trống."
            autoComplete="email"
            value={form.email}
            onChange={(e) => update('email', e.target.value)}
            error={fieldErrors.email}
          />

          <div className="rounded-lg border border-amber-300 bg-amber-50 p-3 text-sm text-amber-950">
            <p className="font-semibold">Trước khi tạo tài khoản</p>
            <ul className="mt-1 list-disc space-y-1 pl-5">
              <li>Đề bài, ảnh/PDF và tin nhắn của em được gửi tới dịch vụ AI bên thứ ba (qua OpenRouter) để đọc đề, tìm kiếm và tạo gợi ý.</li>
              <li>Đừng nhập thông tin cá nhân như địa chỉ, số điện thoại hay tên trường vào đề bài.</li>
              <li>
                Em hãy đọc{' '}
                <Link to="/privacy" className="font-semibold underline" target="_blank" rel="noopener">
                  thông báo quyền riêng tư
                </Link>{' '}
                cùng bố mẹ hoặc người giám hộ.
              </li>
            </ul>
            <label className="mt-3 flex items-start gap-2">
              <input
                type="checkbox"
                className="mt-1 h-4 w-4"
                checked={form.guardianAcknowledged}
                onChange={(e) => update('guardianAcknowledged', e.target.checked)}
              />
              <span>Em đã đọc thông báo này cùng bố mẹ hoặc người giám hộ.</span>
            </label>
            {fieldErrors.guardianAcknowledged && (
              <p className="mt-1 text-rose-700">{fieldErrors.guardianAcknowledged}</p>
            )}
          </div>

          {register.isError && <Alert tone="error">{errorMessage(register.error)}</Alert>}
          <Button type="submit" loading={register.isPending} disabled={!form.guardianAcknowledged}>
            Tạo tài khoản
          </Button>
        </form>
      </Card>
      <p className="mt-4 text-center text-sm text-slate-700">
        Đã có tài khoản?{' '}
        <Link to="/login" className="font-semibold text-teal-800 underline">
          Đăng nhập
        </Link>
      </p>
    </AuthShell>
  );
}
