import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { ArrowRight, Lock, User } from 'lucide-react';
import { Alert, Button } from '../../components/ui';
import { AuthField } from '../../components/auth/AuthField';
import { ROLE_HOME } from '../../app/roles';
import { AuthShell } from '../../components/auth/AuthShell';
import { useLogin } from '../../features/auth/api';
import { errorMessage } from '../../lib/api/client';

export function LoginPage() {
  const login = useLogin();
  const navigate = useNavigate();
  const location = useLocation();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const from = (location.state as { from?: string } | null)?.from;

  function onSubmit(e: FormEvent) {
    e.preventDefault();
    login.mutate({ username, password }, {
      // '/' is the student home, so it counts as "no particular page" and each role goes to its own workspace.
      onSuccess: (user) => navigate(from && from !== '/' ? from : ROLE_HOME[user.role], { replace: true }),
    });
  }

  return (
    <AuthShell>
      <h1 className="text-center text-3xl font-semibold tracking-tight">Đăng nhập</h1>
      <p className="mb-6 mt-2 text-center text-sm leading-6 text-gray-300">Chào em! Đăng nhập để tiếp tục các bài Ngữ văn của mình nhé.</p>
      <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
        <AuthField
          label="Tên đăng nhập"
          icon={User}
          name="username"
          autoComplete="username"
          placeholder="Nhập tên đăng nhập"
          value={username}
          onChange={(e) => setUsername(e.target.value)}
          required
        />
        <AuthField
          label="Mật khẩu"
          icon={Lock}
          name="password"
          type="password"
          autoComplete="current-password"
          placeholder="Nhập mật khẩu"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          required
        />
        {login.isError && <Alert tone="error">{errorMessage(login.error)}</Alert>}
        <Button type="submit" variant="inverse" className="mt-1 min-h-12 w-full rounded-full font-semibold" loading={login.isPending} disabled={!username || !password}>
          Đăng nhập <ArrowRight aria-hidden className="h-4 w-4" />
        </Button>
      </form>
      <p className="mt-6 text-center text-sm text-gray-300">
        Chưa có tài khoản?{' '}
        <Link to="/register" className="font-semibold text-accent-300 hover:underline">
          Tạo tài khoản
        </Link>
      </p>
    </AuthShell>
  );
}
