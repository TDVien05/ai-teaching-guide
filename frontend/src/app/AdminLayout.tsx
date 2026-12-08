import { PanelLeftClose, PanelLeftOpen } from 'lucide';
import { Menu, Upload, Users, type LucideIcon } from 'lucide-react';
import { useState } from 'react';
import { NavLink, Outlet } from 'react-router';
import { MorphingIcon } from '../components/motion/MorphingIcon';
import { SidebarAccount } from '../components/common/SidebarAccount';
import { TutorIcon } from '../components/common/TutorIcon';
import { Wordmark } from '../components/common/Wordmark';
import { cn } from '../lib/utils';

interface Workspace {
  title: string;
  section: string;
  navLabel: string;
  /** Sidebar entries. Add one only when its page exists. */
  items: { to: string; label: string; icon: LucideIcon }[];
}

const ADMIN: Workspace = {
  title: 'Không gian quản trị',
  section: 'Quản trị',
  navLabel: 'Điều hướng quản trị',
  items: [{ to: '/admin/documents', label: 'Tải tài liệu lên', icon: Upload }],
};

const TEACHER: Workspace = {
  title: 'Không gian giảng viên',
  section: 'Giảng dạy',
  navLabel: 'Điều hướng giảng viên',
  items: [{ to: '/teacher/classes', label: 'Lớp học', icon: Users }],
};

const iconButton = 'flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-gray-500 transition hover:bg-fill hover:text-gray-900';

function Sidebar({ workspace, collapsed, onToggleCollapsed, onNavigate }: { workspace: Workspace; collapsed: boolean; onToggleCollapsed: () => void; onNavigate: () => void }) {
  // Collapsing only applies from the md breakpoint; the mobile drawer is always full width.
  const hideWhenCollapsed = collapsed ? 'md:hidden' : '';
  const ToggleIcon = collapsed ? PanelLeftOpen : PanelLeftClose;

  return (
    <>
      <div className={cn('flex items-center gap-2 border-b border-hairline p-3', collapsed && 'md:flex-col')}>
        <TutorIcon className={cn('h-9 w-9 shrink-0', !collapsed && 'md:hidden')} />
        <div className={cn('min-w-0 flex-1', hideWhenCollapsed)}>
          <Wordmark className="h-[18px] text-gray-900" />
          <p className="truncate text-xs text-gray-500">{workspace.title}</p>
        </div>
        <button type="button" onClick={onToggleCollapsed} aria-label={collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'} aria-expanded={!collapsed} className={cn(iconButton, 'hidden md:flex')}>
          <MorphingIcon icon={ToggleIcon} size={16} />
        </button>
      </div>

      <nav className="flex-1 overflow-y-auto p-2" aria-label={workspace.navLabel}>
        <p className={cn('px-2 pb-1 pt-3 text-[11px] font-semibold uppercase tracking-[0.06em] text-gray-500', hideWhenCollapsed)}>{workspace.section}</p>
        <ul className="space-y-0.5">
          {workspace.items.map(({ to, label, icon: Icon }) => (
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

      <SidebarAccount collapsed={collapsed} />
    </>
  );
}

/** Staff workspace: sidebar plus a full-height work area. No chat history and no student job events. */
function WorkspaceLayout({ workspace }: { workspace: Workspace }) {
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
        <Sidebar workspace={workspace} collapsed={collapsed} onToggleCollapsed={() => setCollapsed((value) => !value)} onNavigate={() => setMobileOpen(false)} />
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <div className="flex items-center gap-2 border-b border-hairline px-3 py-2 md:hidden">
          <button type="button" aria-label="Mở thanh bên" aria-expanded={mobileOpen} onClick={() => setMobileOpen(true)} className={iconButton}>
            <Menu aria-hidden className="h-5 w-5" />
          </button>
          <span className="text-sm font-semibold text-gray-900">{workspace.title}</span>
        </div>
        <main id="main" className="min-h-0 flex-1 overflow-y-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
}

export function AdminLayout() {
  return <WorkspaceLayout workspace={ADMIN} />;
}

export function TeacherLayout() {
  return <WorkspaceLayout workspace={TEACHER} />;
}
