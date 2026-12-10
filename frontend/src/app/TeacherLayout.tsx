import { PanelLeftClose, PanelLeftOpen } from 'lucide';
import { ClipboardList, Menu, Plus, Users, type LucideIcon } from 'lucide-react';
import { useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router';
import { SidebarAccount } from '../components/common/SidebarAccount';
import { TutorIcon } from '../components/common/TutorIcon';
import { Wordmark } from '../components/common/Wordmark';
import { MorphingIcon } from '../components/motion/MorphingIcon';
import { useTeacherClasses } from '../features/classes/api';
import { cn } from '../lib/utils';

const SECTIONS: { to: string; label: string; icon: LucideIcon }[] = [
  { to: '/teacher/classes', label: 'Lớp học', icon: Users },
  { to: '/teacher/assignments', label: 'Bài tập', icon: ClipboardList },
];

const iconButton = 'flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-gray-500 transition hover:bg-fill hover:text-gray-900';
const groupTitle = 'px-2 pb-1 pt-4 text-[11px] font-semibold uppercase tracking-[0.06em] text-gray-500';
const row = 'flex min-h-10 items-center gap-3 rounded-[10px] px-2.5 text-sm font-medium transition duration-200 ease-apple';
const rowState = (active: boolean) => (active ? 'bg-active text-gray-900' : 'text-gray-600 hover:bg-hover hover:text-gray-900');

function Count({ value }: { value: number | undefined }) {
  if (value === undefined) return null;
  return <span className="ml-auto shrink-0 rounded-full bg-fill px-2 py-0.5 text-xs font-semibold tabular-nums text-gray-600">{value}</span>;
}

/** Collapsed state of the sidebar: the dark icon strip. Same links as the panel, shown as icons with accessible names. */
function CollapsedRail({ onExpand }: { onExpand: () => void }) {
  return (
    <div className="keep-light hidden min-h-0 flex-1 flex-col items-center gap-2 py-3 md:flex">
      <TutorIcon className="mb-1 h-9 w-9" />
      <button type="button" onClick={onExpand} aria-label="Mở rộng thanh bên" aria-expanded={false} title="Mở rộng thanh bên" className="flex h-10 w-10 cursor-pointer items-center justify-center rounded-2xl text-gray-400 transition hover:bg-white/10 hover:text-white">
        <MorphingIcon icon={PanelLeftOpen} size={16} />
      </button>
      <nav aria-label="Điều hướng giảng viên" className="flex flex-col items-center gap-2">
        {SECTIONS.map(({ to, label, icon: Icon }) => (
          <NavLink
            key={to}
            to={to}
            end
            title={label}
            aria-label={label}
            className={({ isActive }) => cn('flex h-10 w-10 items-center justify-center rounded-2xl transition', isActive ? 'bg-white/15 text-white' : 'text-gray-400 hover:bg-white/10 hover:text-white')}
          >
            <Icon aria-hidden className="h-[18px] w-[18px]" />
          </NavLink>
        ))}
      </nav>
      <SidebarAccount collapsed className="mt-auto border-white/10 text-gray-300 [&_button]:text-gray-400 [&_button:hover]:text-white" />
    </div>
  );
}

function Panel({ onToggle, onNavigate }: { onToggle: () => void; onNavigate: () => void }) {
  const classes = useTeacherClasses();
  const location = useLocation();
  const activeClass = new URLSearchParams(location.search).get('class');
  const list = classes.data ?? [];

  return (
    <>
      <div className="flex items-center gap-2 border-b border-hairline p-3">
        <TutorIcon className="h-9 w-9 shrink-0 md:hidden" />
        <div className="min-w-0 flex-1">
          <Wordmark className="h-[18px] text-gray-900" />
          <p className="truncate text-xs text-gray-500">Không gian giảng viên</p>
        </div>
        <button type="button" onClick={onToggle} aria-label="Thu gọn thanh bên" aria-expanded className={cn(iconButton, 'hidden md:flex')}>
          <MorphingIcon icon={PanelLeftClose} size={16} />
        </button>
      </div>

      <nav className="flex-1 overflow-y-auto p-2" aria-label="Điều hướng giảng viên">
        <p className={groupTitle}>Giảng dạy</p>
        <ul className="space-y-0.5">
          {SECTIONS.map(({ to, label, icon: Icon }) => (
            <li key={to}>
              <NavLink to={to} end onClick={onNavigate} className={({ isActive }) => cn(row, rowState(isActive))}>
                <Icon aria-hidden className="h-[18px] w-[18px] shrink-0" />
                <span className="truncate">{label}</span>
                {to === '/teacher/classes' && <Count value={classes.data?.length} />}
              </NavLink>
            </li>
          ))}
        </ul>

        <p className={groupTitle}>Lớp của tôi</p>
        {classes.isPending && <p className="px-2.5 py-2 text-sm text-gray-500">Đang tải…</p>}
        {classes.isError && <p className="px-2.5 py-2 text-sm text-gray-500">Chưa tải được danh sách lớp.</p>}
        <ul className="space-y-0.5">
          {list.map((classroom) => {
            const active = location.pathname === '/teacher/assignments' && activeClass === classroom.id;
            return (
              <li key={classroom.id}>
                <NavLink to={`/teacher/assignments?class=${classroom.id}`} onClick={onNavigate} className={cn(row, rowState(active))} aria-current={active ? 'page' : undefined}>
                  <span aria-hidden className="h-2 w-2 shrink-0 rounded-full bg-accent-700" />
                  <span className="truncate">{classroom.name}</span>
                  <Count value={classroom.memberCount} />
                </NavLink>
              </li>
            );
          })}
        </ul>
        <NavLink to="/teacher/classes" onClick={onNavigate} className={cn(row, 'mt-1 text-accent-800 hover:bg-hover')}>
          <Plus aria-hidden className="h-[18px] w-[18px] shrink-0" />
          <span>Tạo lớp mới</span>
        </NavLink>
      </nav>

      <SidebarAccount />
    </>
  );
}

/** Teacher workspace: one sidebar with two states (the white panel with sections and classes, or the dark icon strip) and the work area as its own card. */
export function TeacherLayout() {
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);

  return (
    <div className="relative flex h-dvh overflow-hidden bg-gray-100 md:gap-3 md:p-3">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded focus:bg-surface focus:px-3 focus:py-2">
        Bỏ qua tới nội dung chính
      </a>
      {mobileOpen && <button type="button" aria-label="Đóng thanh bên" className="absolute inset-0 z-10 bg-black/40 md:hidden" onClick={() => setMobileOpen(false)} />}
      <aside
        className={cn(
          'absolute inset-y-0 left-0 z-20 flex w-72 shrink-0 flex-col border-r border-hairline bg-surface transition-[translate,visibility,width,background-color] duration-200 ease-out md:visible md:relative md:translate-x-0 md:rounded-3xl md:border',
          mobileOpen ? 'visible translate-x-0' : 'invisible -translate-x-full',
          collapsed && 'md:w-14 md:border-transparent md:bg-[#1d1d1f]',
        )}
      >
        <div className={cn('flex min-h-0 flex-1 flex-col', collapsed && 'md:hidden')}>
          <Panel onToggle={() => setCollapsed(true)} onNavigate={() => setMobileOpen(false)} />
        </div>
        {collapsed && <CollapsedRail onExpand={() => setCollapsed(false)} />}
      </aside>
      <div className="flex min-w-0 flex-1 flex-col bg-surface md:overflow-hidden md:rounded-3xl md:border md:border-hairline">
        <div className="flex items-center gap-2 border-b border-hairline px-3 py-2 md:hidden">
          <button type="button" aria-label="Mở thanh bên" aria-expanded={mobileOpen} onClick={() => setMobileOpen(true)} className={iconButton}>
            <Menu aria-hidden className="h-5 w-5" />
          </button>
          <span className="text-sm font-semibold text-gray-900">Không gian giảng viên</span>
        </div>
        <main id="main" className="min-h-0 flex-1 overflow-y-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
