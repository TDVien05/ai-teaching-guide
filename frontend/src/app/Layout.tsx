import { BarChart3, ClipboardList, Map as MapIcon, Plus, Settings, ShieldCheck, Users, X } from 'lucide-react';
import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router';
import { TutorIcon } from '../components/common/TutorIcon';
import { Wordmark } from '../components/common/Wordmark';
import { WorkspaceLayout, type NavGroup, type SidebarSlotState } from '../components/common/WorkspaceLayout';
import { usePageEnter } from '../components/motion/usePageEnter';
import { useSmoothScroll, type ScrollMode } from '../components/motion/useSmoothScroll';
import { ThemeToggle } from '../components/common/ThemeToggle';
import { assignmentKeys } from '../features/assignments/api';
import { useMe } from '../features/auth/api';
import { CHAT_HISTORY_EVENT, loadChatStore, saveChatStore, type ChatStore } from '../features/chat/localHistory';
import { buttonVariants } from '../components/ui';

const LEARNING: NavGroup = {
  title: 'Học tập cùng AI',
  pin: true,
  entries: [
    { key: 'chat', to: '/', label: 'Trợ giảng Ngữ văn', icon: TutorIcon, end: true },
    { key: 'assignments', to: '/assignments', label: 'Bài tập & lộ trình', icon: MapIcon },
    { key: 'statistics', to: '/statistics', label: 'Thống kê học tập', icon: BarChart3 },
    { key: 'classes', to: '/classes', label: 'Lớp học của em', icon: Users },
    { key: 'classwork', to: '/classwork', label: 'Bài tập lớp giao', icon: ClipboardList },
  ],
};

const SETTINGS: NavGroup = {
  title: 'Cài đặt & hỗ trợ',
  pin: true,
  entries: [
    { key: 'settings', to: '/settings', label: 'Cài đặt', icon: Settings },
    { key: 'privacy', to: '/privacy', label: 'Quyền riêng tư', icon: ShieldCheck },
  ],
};

function ConversationHistory({ userId, onNavigate }: { userId: string; onNavigate: () => void }) {
  const storeKey = `study-guide-general-chat:${userId}`;
  const location = useLocation();
  const navigate = useNavigate();
  const [store, setStore] = useState<ChatStore>(() => loadChatStore(storeKey));
  const requestedId = new URLSearchParams(location.search).get('conversation');
  const activeId = location.pathname === '/' ? requestedId ?? store.activeId : null;

  useEffect(() => {
    setStore(loadChatStore(storeKey));
    function refresh(event: Event) {
      const detail = (event as CustomEvent<{ storeKey: string }>).detail;
      if (detail?.storeKey === storeKey) setStore(loadChatStore(storeKey));
    }
    window.addEventListener(CHAT_HISTORY_EVENT, refresh);
    return () => window.removeEventListener(CHAT_HISTORY_EVENT, refresh);
  }, [storeKey]);

  function deleteConversation(id: string, title: string) {
    if (!window.confirm(`Xóa cuộc trò chuyện “${title}”?`)) return;
    const conversations = store.conversations.filter((conversation) => conversation.id !== id);
    const activeId = store.activeId === id ? conversations[0]?.id ?? null : store.activeId;
    const nextStore = { activeId, conversations };
    setStore(nextStore);
    saveChatStore(storeKey, nextStore, 'sidebar');
    if (location.pathname === '/' && activeId === id) {
      navigate(activeId ? `/?conversation=${encodeURIComponent(activeId)}` : '/?new=1', { replace: true });
    }
  }

  return (
    <section aria-labelledby="chat-history-title">
      <h2 id="chat-history-title" className="flex h-8 items-center px-2 text-xs font-medium text-gray-500">Lịch sử trò chuyện</h2>
      {store.conversations.length === 0 ? (
        <p className="px-2 py-2 text-sm leading-6 text-gray-500">Các câu hỏi của em sẽ được lưu ở đây.</p>
      ) : (
        <ul className="max-h-64 space-y-0.5 overflow-y-auto">
          {[...store.conversations].sort((a, b) => b.updatedAt.localeCompare(a.updatedAt)).map((conversation) => (
            <li key={conversation.id} className={`group flex items-center gap-1 rounded-md transition-colors duration-150 ${conversation.id === activeId ? 'bg-active' : 'hover:bg-hover'}`}>
              <Link onClick={onNavigate} to={`/?conversation=${encodeURIComponent(conversation.id)}`} className="min-w-0 flex-1 truncate px-2 py-2 text-left text-sm text-gray-800 md:py-1.5" aria-current={conversation.id === activeId ? 'page' : undefined}>
                {conversation.title}
              </Link>
              <button type="button" aria-label={`Xóa ${conversation.title}`} title="Xóa cuộc trò chuyện" onClick={() => deleteConversation(conversation.id, conversation.title)} className="mr-1 rounded-lg p-1.5 text-gray-400 opacity-60 transition hover:bg-active hover:text-[#ff3b30] hover:opacity-100 focus-visible:text-[#ff3b30] focus-visible:opacity-100 group-hover:opacity-100">
                <X aria-hidden className="h-4 w-4" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

export function Layout() {
  const me = useMe();
  const queryClient = useQueryClient();
  const location = useLocation();
  const user = me.data;
  const isChatHome = location.pathname === '/';
  const mainRef = useRef<HTMLElement>(null);
  const contentRef = useRef<HTMLDivElement>(null);
  const scrollMode: ScrollMode = isChatHome ? 'none' : user ? 'element' : 'window';
  useSmoothScroll(scrollMode, mainRef, contentRef, location.pathname);
  usePageEnter(contentRef, location.pathname);

  useEffect(() => {
    // Links that change the page on purpose (next step, back to the roadmap) ask for the new heading to get focus.
    if (!(location.state as { focusHeading?: boolean } | null)?.focusHeading) return;
    const heading = mainRef.current?.querySelector('h1');
    heading?.setAttribute('tabindex', '-1');
    heading?.focus({ preventScroll: true });
  }, [location.key]);

  useEffect(() => {
    // Job events are a student endpoint. An admin passes through this layout for a moment right after logging in.
    if (user?.role !== 'STUDENT' || typeof EventSource === 'undefined') return;
    const source = new EventSource('/api/v1/jobs/events', { withCredentials: true });
    const onJob = (event: MessageEvent<string>) => {
      try {
        const job = JSON.parse(event.data) as { type?: string; conversationId?: string; status?: string };
        if (job.type === 'CHAT' && job.conversationId) {
          const key = `study-guide-chat-job-results:${user.id}`;
          const pending = JSON.parse(localStorage.getItem(key) ?? '[]') as unknown[];
          localStorage.setItem(key, JSON.stringify([...pending, job].slice(-20)));
        }
        if (job.type === 'STEP_CHAT' && job.status === 'SUCCEEDED') {
          // A hint changes the level and count shown on the step and in the statistics.
          void queryClient.invalidateQueries({ queryKey: assignmentKeys.all });
          void queryClient.invalidateQueries({ queryKey: ['statistics'] });
        }
        window.dispatchEvent(new CustomEvent('study-guide-job', { detail: job }));
      } catch { /* ignore malformed SSE events; the reconnect flow will send the latest state */ }
    };
    source.addEventListener('job', onJob as EventListener);
    return () => { source.removeEventListener('job', onJob as EventListener); source.close(); };
  }, [user?.id, user?.role, queryClient]);

  const footer = (
    <footer className="shrink-0 border-t border-hairline">
      <div className="flex flex-wrap gap-x-4 gap-y-1 px-4 py-3 text-xs text-gray-500 sm:px-6 lg:px-8">
        <span>AI Study Guide giúp em tự học Ngữ văn, không thay thế thầy cô và không viết bài hộ.</span>
        <Link to="/privacy" className="font-medium text-accent-800 hover:underline">Quyền riêng tư</Link>
      </div>
    </footer>
  );

  if (user) {
    const newChat = ({ collapsed, close }: SidebarSlotState) => (
      <Link to="/?new=1" onClick={close} aria-label="Cuộc trò chuyện mới" className={buttonVariants({ className: collapsed ? 'md:w-8 md:px-0' : '' })}>
        <Plus aria-hidden className="h-4 w-4 shrink-0" />
        <span className={collapsed ? 'md:sr-only' : ''}>Cuộc trò chuyện mới</span>
      </Link>
    );
    const history = ({ close }: SidebarSlotState): NavGroup => ({
      entries: [],
      content: <ConversationHistory userId={user.id} onNavigate={close} />,
    });

    return (
      <WorkspaceLayout
        title="Học tập cùng AI"
        navLabel="Điều hướng học tập"
        top={newChat}
        groups={[history, LEARNING, SETTINGS]}
        main={
          <main ref={mainRef} id="main" className={isChatHome ? 'min-h-0 min-w-0 flex-1 overflow-hidden' : 'app-backdrop min-h-0 min-w-0 flex-1 overflow-y-auto'}>
            {/* One wrapper for Lenis and the page transition. Signed-in pages scroll it, footer included. */}
            <div ref={contentRef} className={isChatHome ? 'h-full' : 'flex min-h-full flex-col'}>
              <div className={isChatHome ? 'h-full' : 'flex-1 px-4 py-5 sm:px-6 lg:px-8 lg:py-7'}>
                <Outlet />
              </div>
              {!isChatHome && footer}
            </div>
          </main>
        }
      />
    );
  }

  return (
    <div className="app-backdrop flex min-h-dvh flex-col">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded focus:bg-surface focus:px-3 focus:py-2">
        Bỏ qua tới nội dung chính
      </a>
      <header className="glass z-30 shrink-0 border-b border-hairline">
        <div className="flex w-full items-center gap-2 px-4 py-2.5 sm:px-6 lg:px-8">
          <Link to="/" aria-label="AI Study Guide, trang chủ" className="flex min-w-0 items-center gap-2 text-gray-900 sm:gap-3">
            <TutorIcon className="h-8 w-8 sm:hidden" />
            <Wordmark className="hidden h-[22px] sm:block" />
            <span className="hidden border-l border-hairline pl-3 text-xs text-gray-500 lg:block">Học thông minh hơn mỗi ngày</span>
          </Link>
          <ThemeToggle className="ml-auto" />
        </div>
      </header>
      <main id="main" className="mx-auto w-full max-w-5xl flex-1 px-4 py-8 sm:px-6"><div ref={contentRef}><Outlet /></div></main>
      {!isChatHome && footer}
    </div>
  );
}
