import { Link, NavLink, Outlet, useNavigate } from 'react-router';
import { useLogout, useMe } from '../features/auth/api';

const navClass = ({ isActive }: { isActive: boolean }) =>
  `rounded-lg px-3 py-2 text-sm font-medium whitespace-nowrap ${isActive ? 'bg-teal-50 text-teal-800' : 'text-slate-700 hover:bg-slate-100'}`;

export function Layout() {
  const me = useMe();
  const logout = useLogout();
  const navigate = useNavigate();
  const user = me.data;

  return (
    <div className="flex min-h-dvh flex-col">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded focus:bg-white focus:px-3 focus:py-2">
        Bỏ qua tới nội dung chính
      </a>
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-4xl flex-wrap items-center justify-between gap-2 px-4 py-3">
          <Link to="/" className="flex items-center gap-2 text-lg font-bold text-teal-800">
            <span aria-hidden className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-teal-700 text-white">
              ✦
            </span>
            AI Study Guide
          </Link>
          {user && (
            <nav aria-label="Điều hướng chính" className="-mx-1 flex max-w-full gap-1 overflow-x-auto px-1">
              <NavLink to="/" end className={navClass}>
                Bài tập
              </NavLink>
              <NavLink to="/statistics" className={navClass}>
                Thống kê
              </NavLink>
              <NavLink to="/settings" className={navClass}>
                Cài đặt
              </NavLink>
              <button
                type="button"
                className="rounded-lg px-3 py-2 text-sm font-medium whitespace-nowrap text-slate-700 hover:bg-slate-100"
                onClick={() => logout.mutate(undefined, { onSettled: () => navigate('/login', { replace: true }) })}
                disabled={logout.isPending}
              >
                Đăng xuất
              </button>
            </nav>
          )}
        </div>
      </header>

      <main id="main" className="mx-auto w-full max-w-4xl flex-1 px-4 py-6">
        <Outlet />
      </main>

      <footer className="border-t border-slate-200 bg-white">
        <div className="mx-auto flex max-w-4xl flex-wrap gap-x-4 gap-y-1 px-4 py-4 text-xs text-slate-600">
          <span>AI Study Guide giúp em tự học, không thay thế thầy cô và không đưa đáp án.</span>
          <Link to="/privacy" className="underline">
            Quyền riêng tư
          </Link>
        </div>
      </footer>
    </div>
  );
}
