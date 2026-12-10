import { LogOut } from 'lucide-react';
import { useNavigate } from 'react-router';
import { useLogout, useMe } from '../../features/auth/api';
import { cn } from '../../lib/utils';
import { ThemeToggle } from './ThemeToggle';

/** Who is signed in, plus the sign-out button, at the bottom of every workspace sidebar. */
export function SidebarAccount({ collapsed = false, className }: { collapsed?: boolean; className?: string }) {
  const me = useMe();
  const logout = useLogout();
  const navigate = useNavigate();
  const name = me.data?.displayName ?? '';

  return (
    <div className={cn('flex items-center gap-2 border-t border-hairline p-3', collapsed && 'md:flex-col', className)}>
      <span aria-hidden className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-gradient-to-b from-gray-400 to-gray-500 text-sm font-semibold text-white">
        {name.charAt(0).toUpperCase()}
      </span>
      <span className={cn('min-w-0 flex-1 truncate text-sm font-semibold text-gray-700', collapsed && 'md:hidden')}>{name}</span>
      <ThemeToggle />
      <button
        type="button"
        aria-label="Đăng xuất"
        title="Đăng xuất"
        disabled={logout.isPending}
        onClick={() => logout.mutate(undefined, { onSettled: () => navigate('/login', { replace: true }) })}
        className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-gray-500 transition hover:bg-fill hover:text-gray-900"
      >
        <LogOut aria-hidden className="h-4 w-4" />
      </button>
    </div>
  );
}
