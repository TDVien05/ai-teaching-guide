import { PanelLeftClose, PanelLeftOpen } from 'lucide';
import { Menu } from 'lucide-react';
import { useCallback, useEffect, useState, type ComponentType, type ReactNode } from 'react';
import { Link, Outlet, useLocation } from 'react-router';
import { cn } from '../../lib/utils';
import { MorphingIcon } from '../motion/MorphingIcon';
import { SidebarAccount } from './SidebarAccount';
import { TutorIcon } from './TutorIcon';
import { Wordmark } from './Wordmark';

/*
 * The sidebar shell for every signed-in role (student, teacher, admin), in the style of shadcn's Sidebar: a flat panel
 * with a header, grouped menu buttons and an account footer, that collapses to an icon rail (16rem to 3rem) and is a
 * drawer below `md`. Ctrl/Cmd+B toggles it. The collapse is a short CSS transition and is instant under reduced motion.
 */

export interface NavEntry {
  key: string;
  to: string;
  label: string;
  icon?: ComponentType<{ className?: string }>;
  /** A small dot instead of an icon (used for classes). */
  dot?: boolean;
  count?: number;
  /** Overrides the path check, for entries that differ only by query string. */
  active?: boolean;
  /** Match the path exactly. Otherwise sub-paths count as active too. */
  end?: boolean;
  accent?: boolean;
}

export interface NavGroup {
  title?: string;
  /** A status line shown above the entries, such as "loading". */
  note?: string;
  entries: NavEntry[];
  /** Sit at the bottom of the sidebar, under whatever grows (the first pinned group takes the free space above it). */
  pin?: boolean;
  /** Extra content under the entries, such as a list. Hidden while the sidebar is collapsed. */
  content?: ReactNode;
}

/** What a slot needs to know about the sidebar. */
export interface SidebarSlotState {
  collapsed: boolean;
  /** Closes the drawer on small screens; call it after navigating. */
  close: () => void;
}

const KEY = 'study-guide-sidebar-collapsed';
const iconButton = 'flex h-9 w-9 shrink-0 items-center justify-center rounded-lg text-gray-500 transition hover:bg-fill hover:text-gray-900';

function useSidebarState() {
  const [collapsed, setCollapsed] = useState(() => {
    try {
      return localStorage.getItem(KEY) === '1';
    } catch {
      return false;
    }
  });
  const [mobileOpen, setMobileOpen] = useState(false);

  const toggleCollapsed = useCallback(() => {
    setCollapsed((value) => {
      try {
        localStorage.setItem(KEY, value ? '0' : '1');
      } catch { /* the choice lasts until reload */ }
      return !value;
    });
  }, []);

  // Ctrl/Cmd+B, as in Animate UI's sidebar. Ignored while typing.
  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key.toLowerCase() !== 'b' || !(event.ctrlKey || event.metaKey) || event.altKey || event.shiftKey) return;
      const target = event.target as HTMLElement | null;
      if (target && (target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(target.tagName))) return;
      event.preventDefault();
      if (window.matchMedia('(min-width: 768px)').matches) toggleCollapsed();
      else setMobileOpen((value) => !value);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [toggleCollapsed]);

  return { collapsed, toggleCollapsed, mobileOpen, setMobileOpen };
}

/** The sidebar navigation: groups of menu buttons. The current page is marked with `aria-current`. */
function SidebarNav({ label, groups, collapsed, onNavigate }: { label: string; groups: NavGroup[]; collapsed: boolean; onNavigate: () => void }) {
  const { pathname } = useLocation();

  return (
    <nav aria-label={label} className="flex flex-1 flex-col overflow-y-auto p-2 pb-3">
      {groups.map((group, index) => (
        // Each group is its own section, set apart by space only.
        <div key={group.title ?? index} className={cn(index > 0 && 'mt-4', group.pin && !groups.slice(0, index).some((g) => g.pin) && 'mt-auto pt-4')}>
          {group.title && (
            <p className={cn('flex h-8 items-center px-2 text-xs font-medium text-gray-500 transition-[margin,opacity] duration-200 ease-linear motion-reduce:transition-none', collapsed && 'md:-mt-8 md:opacity-0')}>
              {group.title}
            </p>
          )}
          {group.note && <p className={cn('px-2 py-2 text-sm text-gray-500', collapsed && 'md:hidden')}>{group.note}</p>}
          <ul className="space-y-0.5">
            {group.entries.map((entry) => {
              const active = entry.active ?? (entry.end ? pathname === entry.to : pathname === entry.to || pathname.startsWith(`${entry.to}/`));
              const Icon = entry.icon;
              return (
                <li key={entry.key}>
                  <Link
                    to={entry.to}
                    onClick={onNavigate}
                    aria-label={entry.label}
                    aria-current={active ? 'page' : undefined}
                    title={collapsed ? entry.label : undefined}
                    className={cn(
                      'flex min-h-11 items-center gap-2 rounded-md px-2 text-sm transition-colors duration-150 md:min-h-8',
                      active ? 'bg-active font-medium text-gray-900' : entry.accent ? 'text-accent-800 hover:bg-hover' : 'text-gray-600 hover:bg-hover hover:text-gray-900',
                    )}
                  >
                    <span aria-hidden className="flex h-4 w-4 shrink-0 items-center justify-center">
                      {Icon ? <Icon className="h-4 w-4" /> : <span className="h-2 w-2 rounded-full bg-accent-700" />}
                    </span>
                    <span className={cn('truncate transition-opacity duration-150 motion-reduce:duration-0', collapsed && 'md:opacity-0')}>{entry.label}</span>
                    {entry.count !== undefined && (
                      <span className={cn('ml-auto shrink-0 text-xs tabular-nums text-gray-500', collapsed && 'md:hidden')}>{entry.count}</span>
                    )}
                  </Link>
                </li>
              );
            })}
          </ul>
          {group.content && <div className={cn(collapsed && 'md:hidden')}>{group.content}</div>}
        </div>
      ))}
    </nav>
  );
}

/**
 * The sidebar plus the work area. `top` goes under the header (for example a "new chat" button); `main` replaces the
 * default `<main id="main"><Outlet /></main>` for pages that need to own their scroll container.
 */
export function WorkspaceLayout({
  title,
  navLabel,
  groups,
  top,
  main,
}: {
  title: string;
  navLabel: string;
  groups: (NavGroup | ((state: SidebarSlotState) => NavGroup))[];
  top?: (state: SidebarSlotState) => ReactNode;
  main?: ReactNode;
}) {
  const { collapsed, toggleCollapsed, mobileOpen, setMobileOpen } = useSidebarState();
  const state: SidebarSlotState = { collapsed, close: () => setMobileOpen(false) };

  return (
    <div className="relative flex h-dvh overflow-hidden bg-surface">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded focus:bg-surface focus:px-3 focus:py-2">
        Bỏ qua tới nội dung chính
      </a>
      {mobileOpen && <button type="button" aria-label="Đóng thanh bên" className="absolute inset-0 z-10 bg-black/40 md:hidden" onClick={() => setMobileOpen(false)} />}
      <aside
        className={cn(
          'absolute inset-y-0 left-0 z-20 flex w-72 shrink-0 flex-col overflow-hidden border-r border-hairline bg-gray-100 transition-[translate,visibility] duration-200 ease-out',
          'md:visible md:relative md:translate-x-0 md:transition-[width] md:duration-200 md:ease-linear motion-reduce:transition-none',
          mobileOpen ? 'visible translate-x-0' : 'invisible -translate-x-full',
          collapsed ? 'md:w-12' : 'md:w-64',
        )}
      >
        <div className="relative flex min-h-[3.25rem] items-center gap-2 border-b border-hairline px-2 py-2">
          <TutorIcon className="h-8 w-8 shrink-0 md:hidden" />
          <div className={cn('min-w-0 flex-1 pl-1 md:pr-9 transition-opacity duration-150 motion-reduce:duration-0', collapsed && 'md:opacity-0')}>
            <Wordmark className="h-[18px] text-gray-900" />
            <p className="truncate text-xs text-gray-500">{title}</p>
          </div>
          {/* Pinned to the right edge: at the right when open, centred in the 3rem rail when collapsed. */}
          <button type="button" onClick={toggleCollapsed} aria-label={collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'} aria-expanded={!collapsed} title="Ctrl+B" className={cn(iconButton, 'absolute right-1.5 top-2 hidden md:flex')}>
            <MorphingIcon icon={collapsed ? PanelLeftOpen : PanelLeftClose} size={16} />
          </button>
        </div>
        {top && <div className="shrink-0 px-2 pt-2">{top(state)}</div>}
        <SidebarNav label={navLabel} groups={groups.map((group) => (typeof group === 'function' ? group(state) : group))} collapsed={collapsed} onNavigate={state.close} />
        <SidebarAccount collapsed={collapsed} />
      </aside>
      <div className="flex min-w-0 flex-1 flex-col bg-surface">
        <div className="flex items-center gap-2 border-b border-hairline px-3 py-2 md:hidden">
          <button type="button" aria-label="Mở thanh bên" aria-expanded={mobileOpen} onClick={() => setMobileOpen(true)} className={iconButton}>
            <Menu aria-hidden className="h-5 w-5" />
          </button>
          <span className="text-sm font-semibold text-gray-900">{title}</span>
        </div>
        {main ?? (
          <main id="main" className="min-h-0 flex-1 overflow-y-auto">
            <Outlet />
          </main>
        )}
      </div>
    </div>
  );
}
