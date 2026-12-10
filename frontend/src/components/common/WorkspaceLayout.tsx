import { PanelLeftClose, PanelLeftOpen } from 'lucide';
import { Menu, type LucideIcon } from 'lucide-react';
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Link, Outlet, useLocation } from 'react-router';
import { cn } from '../../lib/utils';
import { MorphingIcon } from '../motion/MorphingIcon';
import { SidebarAccount } from './SidebarAccount';
import { TutorIcon } from './TutorIcon';
import { Wordmark } from './Wordmark';

/*
 * The staff workspace shell (admin and teacher): a sidebar that collapses to an icon rail, with a hover highlight that
 * slides between entries. Motion and behaviour follow Animate UI's Sidebar, written with plain CSS and a little state
 * so the app takes no new dependency: a 280 ms collapse on cubic-bezier(0.77, 0, 0.175, 1), labels that fade into a 2px
 * blur in the first half of the collapse and back in the last half of the expand, group titles that slide up, one shared
 * highlight that fades in where it is and then glides between entries, and Ctrl/Cmd+B.
 * Under reduced motion the collapse is instant.
 */

export interface NavEntry {
  key: string;
  to: string;
  label: string;
  icon?: LucideIcon;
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
}

const KEY = 'study-guide-sidebar-collapsed';
const iconButton = 'flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-gray-500 transition hover:bg-fill hover:text-gray-900';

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

/** The sidebar navigation: one highlight follows the pointer and keyboard focus and returns to the current page. */
function HighlightNav({ label, groups, collapsed, onNavigate }: { label: string; groups: NavGroup[]; collapsed: boolean; onNavigate: () => void }) {
  const host = useRef<HTMLElement>(null);
  const [rect, setRect] = useState<{ top: number; height: number; fresh: boolean } | null>(null);
  const { pathname } = useLocation();

  const measure = useCallback((el: Element | null) => {
    const box = host.current;
    if (!box || !el) {
      setRect(null);
      return;
    }
    const outer = box.getBoundingClientRect();
    const inner = el.getBoundingClientRect();
    const top = Math.round(inner.top - outer.top + box.scrollTop);
    const height = Math.round(inner.height);
    // From nothing it fades in where it is; afterwards it glides from button to button.
    setRect((prev) => (prev && prev.top === top && prev.height === height ? prev : { top, height, fresh: prev === null }));
  }, []);

  const settle = useCallback(() => measure(host.current?.querySelector('[aria-current="page"]') ?? null), [measure]);

  // Re-measure after every render (cheap, and guarded against loops) so the resting highlight tracks the current page.
  useLayoutEffect(() => {
    settle();
  });

  const onOver = (event: React.SyntheticEvent) => {
    const item = (event.target as Element).closest('[data-sidebar-item]');
    if (item) measure(item);
  };

  return (
    <nav
      ref={host}
      aria-label={label}
      onPointerOver={onOver}
      onFocusCapture={onOver}
      onPointerLeave={settle}
      onBlurCapture={settle}
      className="relative flex-1 overflow-y-auto p-2"
    >
      <span
        aria-hidden
        className="pointer-events-none absolute inset-x-2 top-0 rounded-[10px] bg-fill"
        style={{
          transform: `translateY(${rect?.top ?? 0}px)`,
          height: rect?.height ?? 0,
          opacity: rect ? 1 : 0,
          // A little overshoot on the glide stands in for Animate UI's spring (stiffness 500, damping 40).
          transition: rect?.fresh
            ? 'opacity 200ms ease'
            : 'transform 260ms cubic-bezier(0.34, 1.3, 0.64, 1), height 260ms cubic-bezier(0.34, 1.3, 0.64, 1), opacity 200ms ease',
        }}
      />
      {groups.map((group, index) => (
        <div key={group.title ?? index}>
          {group.title && (
            <p className={cn('relative px-2 pb-1 pt-4 text-[11px] font-semibold uppercase tracking-[0.06em] text-gray-500 transition-[margin,opacity] duration-[280ms] ease-[cubic-bezier(0.77,0,0.175,1)] motion-reduce:transition-none', collapsed && 'md:-mt-4 md:opacity-0')}>
              {group.title}
            </p>
          )}
          {group.note && <p className={cn('relative px-2.5 py-2 text-sm text-gray-500', collapsed && 'md:hidden')}>{group.note}</p>}
          <ul className="relative space-y-0.5">
            {group.entries.map((entry) => {
              const active = entry.active ?? (entry.end ? pathname === entry.to : pathname === entry.to || pathname.startsWith(`${entry.to}/`));
              const Icon = entry.icon;
              return (
                <li key={entry.key}>
                  <Link
                    to={entry.to}
                    onClick={onNavigate}
                    data-sidebar-item
                    aria-label={entry.label}
                    aria-current={active ? 'page' : undefined}
                    title={collapsed ? entry.label : undefined}
                    className={cn(
                      'relative flex min-h-10 items-center gap-3 rounded-[10px] px-2.5 text-sm font-medium transition-colors duration-200 ease-apple',
                      active ? 'text-gray-900' : entry.accent ? 'text-accent-800' : 'text-gray-600 hover:text-gray-900',
                    )}
                  >
                    <span aria-hidden className="flex h-[18px] w-[18px] shrink-0 items-center justify-center">
                      {Icon ? <Icon className="h-[18px] w-[18px]" /> : <span className="h-2 w-2 rounded-full bg-accent-700" />}
                    </span>
                    <span className={cn('truncate transition-[opacity,filter] duration-[140ms] ease-out motion-reduce:duration-0', collapsed ? 'md:opacity-0 md:blur-[2px] md:[text-overflow:clip]' : 'delay-[140ms]')}>{entry.label}</span>
                    {entry.count !== undefined && (
                      <span className={cn('ml-auto shrink-0 rounded-md bg-fill px-1.5 py-0.5 text-xs font-semibold tabular-nums text-gray-600 transition-opacity duration-[140ms] ease-out motion-reduce:duration-0', collapsed ? 'md:opacity-0' : 'delay-[140ms]')}>
                        {entry.count}
                      </span>
                    )}
                  </Link>
                </li>
              );
            })}
          </ul>
        </div>
      ))}
    </nav>
  );
}

/**
 * Sidebar plus a full-height work area. `card` draws the sidebar and the work area as two rounded cards on a grey
 * ground (teacher); `flat` is the plain split view (admin).
 */
export function WorkspaceLayout({
  title,
  navLabel,
  groups,
  variant = 'flat',
}: {
  title: string;
  navLabel: string;
  groups: NavGroup[];
  variant?: 'flat' | 'card';
}) {
  const { collapsed, toggleCollapsed, mobileOpen, setMobileOpen } = useSidebarState();
  const card = variant === 'card';

  return (
    <div className={cn('relative flex h-dvh overflow-hidden', card ? 'bg-gray-100 md:gap-3 md:p-3' : 'bg-surface')}>
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded focus:bg-surface focus:px-3 focus:py-2">
        Bỏ qua tới nội dung chính
      </a>
      {mobileOpen && <button type="button" aria-label="Đóng thanh bên" className="absolute inset-0 z-10 bg-black/40 md:hidden" onClick={() => setMobileOpen(false)} />}
      <aside
        className={cn(
          'absolute inset-y-0 left-0 z-20 flex w-72 shrink-0 flex-col overflow-hidden border-r border-hairline transition-[translate,visibility] duration-200 ease-out',
          'md:visible md:relative md:translate-x-0 md:transition-[width] md:duration-[280ms] md:ease-[cubic-bezier(0.77,0,0.175,1)] motion-reduce:transition-none',
          card ? 'bg-surface md:rounded-3xl md:border' : 'bg-gray-100/90 backdrop-blur-2xl',
          mobileOpen ? 'visible translate-x-0' : 'invisible -translate-x-full',
          collapsed ? 'md:w-14' : card ? 'md:w-72' : 'md:w-64',
        )}
      >
        <div className="relative flex min-h-[3.75rem] items-center gap-2 border-b border-hairline px-2.5 py-3">
          <TutorIcon className="h-9 w-9 shrink-0 md:hidden" />
          <div className={cn('min-w-0 flex-1 pl-0.5 md:pr-11 transition-[opacity,filter] duration-[140ms] ease-out motion-reduce:duration-0', collapsed ? 'md:opacity-0 md:blur-[2px]' : 'delay-[140ms]')}>
            <Wordmark className="h-[18px] text-gray-900" />
            <p className="truncate text-xs text-gray-500">{title}</p>
          </div>
          {/* Pinned to the sidebar's right edge: it stays at the right when open and sits centred in the rail when collapsed. */}
          <button type="button" onClick={toggleCollapsed} aria-label={collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên'} aria-expanded={!collapsed} title="Ctrl+B" className={cn(iconButton, 'absolute right-2.5 top-3 hidden md:flex')}>
            <MorphingIcon icon={collapsed ? PanelLeftOpen : PanelLeftClose} size={16} />
          </button>
        </div>
        <HighlightNav label={navLabel} groups={groups} collapsed={collapsed} onNavigate={() => setMobileOpen(false)} />
        <SidebarAccount collapsed={collapsed} />
      </aside>
      <div className={cn('flex min-w-0 flex-1 flex-col bg-surface', card && 'md:overflow-hidden md:rounded-3xl md:border md:border-hairline')}>
        <div className="flex items-center gap-2 border-b border-hairline px-3 py-2 md:hidden">
          <button type="button" aria-label="Mở thanh bên" aria-expanded={mobileOpen} onClick={() => setMobileOpen(true)} className={iconButton}>
            <Menu aria-hidden className="h-5 w-5" />
          </button>
          <span className="text-sm font-semibold text-gray-900">{title}</span>
        </div>
        <main id="main" className="min-h-0 flex-1 overflow-y-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
}

