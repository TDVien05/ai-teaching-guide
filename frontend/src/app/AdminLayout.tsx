import { PanelLeftClose, PanelLeftOpen } from 'lucide';
import { LogOut, Menu, Upload } from 'lucide-react';
import { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router';
import { MorphingIcon } from '../components/motion/MorphingIcon';
import { TutorIcon } from '../components/TutorIcon';
import { Wordmark } from '../components/Wordmark';
import { useLogout, useMe } from '../features/auth/api';
import { cn } from '../lib/utils';

/** Sidebar entries. Add one only when its page exists. */
const NAV_ITEMS = [{ to: '/admin/documents', label: 'Tải tài liệu lên', icon: Upload }];

const iconButton = 'flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-gray-500 transition hover:bg-fill hover:text-gray-900';

function Sidebar({ collapsed, onToggleCollapsed, onNavigate }: { collapsed: boolean; onToggleCollapsed: () => void; onNavigate: () => void }) {
  const me = useMe();
  const logout = useLogout();
  const navigate = useNavigate();
  const name = me.data?.displayName ?? '';
  // Collapsing only applies from the md breakpoint; the mobile drawer is always full width.
  const hideWhenCollapsed = collapsed ? 'md:hidden' : '';
  const ToggleIcon = collapsed ? PanelLeftOpen : PanelLeftClose;

  return (
    <>
      <div className={cn('flex items-center gap-2 border-b border-hairline p-3', collapsed && 'md:flex-col')}>
        <TutorIcon className={cn('h-9 w-9 shrink-0', !collapsed && 'md:hidden')} />
        <div className={cn('min-w-0 flex-1', hideWhenCollapsed)}>
          <Wordmark className="h-[18px] text-gray-900" />
          <p className="truncate text-xs text-gray-500">Không gian quản trị</p>
        </div>
        <button type="button" onClick={onToggleCollapsed} aria-label={collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'} aria-expanded={!collapsed} className={cn(iconButton, 'hidden md:flex')}>
          <MorphingIcon icon={ToggleIcon} size={16} />
        </button>
      </div>

      <nav className="flex-1 overflow-y-auto p-2" aria-label="Điều hướng quản trị">
        <p className={cn('px-2 pb-1 pt-3 text-[11px] font-semibold uppercase tracking-[0.06em] text-gray-500', hideWhenCollapsed)}>Quản trị</p>
        <ul className="space-y-0.5">
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
            <li key={to}>
              <NavLink
                to={to}
                onClick={onNavigate}
                title={label}
                className={({ isActive }) => cn(
                  'flex min-h-10 items-center gap-3 rounded-[10px] px-2.5 text-sm font-medium transition duration-200 ease-apple',
                  collapsed && 'md:justify-center md:px-0',
                  isActive ? 'bg-black/[0.06] text-gray-900' : 'text-gray-600 hover:bg-black/[0.04] hover:text-gray-900',
                )}
              >
                <Icon aria-hidden className="h-[18px] w-[18px] shrink-0" />
                <span className={cn('truncate', collapsed && 'md:sr-only')}>{label}</span>
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>

      <div className={cn('flex items-center gap-2 border-t border-hairline p-3', collapsed && 'md:flex-col')}>
        <span aria-hidden className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-gradient-to-b from-gray-400 to-gray-500 text-sm font-semibold text-white">
          {name.charAt(0).toUpperCase()}
        </span>
        <span className={cn('min-w-0 flex-1 truncate text-sm font-semibold text-gray-700', hideWhenCollapsed)}>{name}</span>
        <button
          type="button"
          aria-label="Đăng xuất"
          title="Đăng xuất"
          disabled={logout.isPending}
          onClick={() => logout.mutate(undefined, { onSettled: () => navigate('/login', { replace: true }) })}
          className={iconButton}
        >
          <LogOut aria-hidden className="h-4 w-4" />
        </button>
      </div>
    </>
  );
}

/** Admin workspace: sidebar plus a full-height work area. No chat history and no student job events. */
export function AdminLayout() {
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);

  return (
    <div className="relative flex h-dvh overflow-hidden bg-white">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded focus:bg-white focus:px-3 focus:py-2">
        Bỏ qua tới nội dung chính
      </a>
      {mobileOpen && <button type="button" aria-label="Đóng thanh bên" className="absolute inset-0 z-10 bg-gray-900/30 md:hidden" onClick={() => setMobileOpen(false)} />}
      <aside
        className={cn(
          'absolute inset-y-0 left-0 z-20 flex w-64 shrink-0 flex-col border-r border-hairline bg-gray-100/90 backdrop-blur-2xl transition-[translate,visibility] duration-200 ease-out md:visible md:relative md:translate-x-0',
          mobileOpen ? 'visible translate-x-0' : 'invisible -translate-x-full',
          collapsed && 'md:w-16',
        )}
      >
        <Sidebar collapsed={collapsed} onToggleCollapsed={() => setCollapsed((value) => !value)} onNavigate={() => setMobileOpen(false)} />
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="flex items-center gap-2 border-b border-hairline px-3 py-2 md:hidden">
          <button type="button" aria-label="Mở thanh bên" aria-expanded={mobileOpen} onClick={() => setMobileOpen(true)} className={iconButton}>
            <Menu aria-hidden className="h-5 w-5" />
          </button>
          <span className="text-sm font-semibold text-gray-900">Không gian quản trị</span>
        </div>
        <main id="main" className="min-h-0 flex-1 overflow-y-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
