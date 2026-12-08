import { useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { Alert, Button, Card, TextField } from '../../components/ui';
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
      <h1 className="mb-2 text-2xl font-semibold">Đăng nhập</h1>
      <p className="mb-6 text-sm text-gray-600">Chào em! Đăng nhập để tiếp tục các bài Ngữ văn của mình nhé.</p>
      <Card>
        <form onSubmit={onSubmit} className="flex flex-col gap-4" noValidate>
          <TextField
            label="Tên đăng nhập"
            name="username"
            autoComplete="username"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            required
          />
          <TextField
            label="Mật khẩu"
            name="password"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
          {login.isError && <Alert tone="error">{errorMessage(login.error)}</Alert>}
          <Button type="submit" loading={login.isPending} disabled={!username || !password}>
            Đăng nhập
          </Button>
        </form>
      </Card>
      <p className="mt-4 text-center text-sm text-gray-700">
        Chưa có tài khoản?{' '}
        <Link to="/register" className="font-semibold text-accent-800 underline">
          Tạo tài khoản
        </Link>
      </p>
    </AuthShell>
  );
}
