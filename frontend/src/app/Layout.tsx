import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router';
import { TutorIcon } from '../components/TutorIcon';
import { useLogout, useMe } from '../features/auth/api';
import { CHAT_HISTORY_EVENT, loadChatStore, saveChatStore, type ChatStore } from '../features/chat/localHistory';

const sideLinkClass = ({ isActive }: { isActive: boolean }) =>
  `flex min-h-10 items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium transition-colors ${isActive ? 'bg-teal-100/80 text-teal-900' : 'text-slate-600 hover:bg-white/80 hover:text-slate-900'}`;

function AppNavigation({ onNavigate }: { onNavigate: () => void }) {
  return (
    <>
      <div className="px-3 pb-2 pt-5 text-[11px] font-bold uppercase tracking-[0.12em] text-slate-400">Học tập cùng AI</div>
      <nav className="space-y-1" aria-label="Điều hướng học tập">
        <NavLink onClick={onNavigate} to="/" end className={sideLinkClass}><TutorIcon className="h-6 w-6" /> Trợ giảng AI <span className="ml-auto rounded-full bg-emerald-100 px-2 py-0.5 text-[10px] text-emerald-800">Học tập</span></NavLink>
        <NavLink onClick={onNavigate} to="/assignments" className={sideLinkClass}><span aria-hidden>▤</span> Bài tập &amp; lộ trình</NavLink>
        <NavLink onClick={onNavigate} to="/statistics" className={sideLinkClass}><span aria-hidden>▥</span> Thống kê học tập</NavLink>
      </nav>
      <div className="mt-auto border-t border-teal-900/10 pt-3">
        <div className="px-3 pb-2 text-[11px] font-bold uppercase tracking-[0.12em] text-slate-400">Cài đặt &amp; hỗ trợ</div>
        <NavLink onClick={onNavigate} to="/settings" className={sideLinkClass}><span aria-hidden>⚙</span> Cài đặt</NavLink>
        <Link onClick={onNavigate} to="/privacy" className="flex min-h-10 items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium text-slate-600 hover:bg-white/80"><span aria-hidden>ⓘ</span> Quyền riêng tư</Link>
      </div>
    </>
  );
}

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
    <section className="mt-5 flex min-h-0 flex-1 flex-col">
      <h2 className="px-3 text-[11px] font-bold uppercase tracking-[0.12em] text-slate-400">Lịch sử trò chuyện</h2>
      {store.conversations.length === 0 ? (
        <p className="px-3 py-3 text-sm leading-6 text-slate-500">Các câu hỏi của em sẽ được lưu ở đây.</p>
      ) : (
        <ul className="mt-2 min-h-0 flex-1 space-y-1 overflow-y-auto">
          {[...store.conversations].sort((a, b) => b.updatedAt.localeCompare(a.updatedAt)).map((conversation) => (
            <li key={conversation.id} className={`group flex items-center gap-1 rounded-xl ${conversation.id === activeId ? 'bg-teal-100/80' : 'hover:bg-white/80'}`}>
              <Link onClick={onNavigate} to={`/?conversation=${encodeURIComponent(conversation.id)}`} className="min-w-0 flex-1 truncate px-3 py-2.5 text-left text-sm text-slate-800" aria-current={conversation.id === activeId ? 'page' : undefined}>
                {conversation.title}
              </Link>
              <button type="button" aria-label={`Xóa ${conversation.title}`} title="Xóa cuộc trò chuyện" onClick={() => deleteConversation(conversation.id, conversation.title)} className="mr-1 rounded-lg p-1.5 text-slate-400 hover:bg-white hover:text-rose-700 focus-visible:text-rose-700">
                <span aria-hidden>×</span>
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
  const logout = useLogout();
  const navigate = useNavigate();
  const location = useLocation();
  const user = me.data;
  const isChatHome = location.pathname === '/';
  const [sidebarOpen, setSidebarOpen] = useState(false);

  useEffect(() => {
    if (!user?.id || typeof EventSource === 'undefined') return;
    const source = new EventSource('/api/v1/jobs/events', { withCredentials: true });
    const onJob = (event: MessageEvent<string>) => {
      try {
        const job = JSON.parse(event.data) as { type?: string; conversationId?: string };
        if (job.type === 'CHAT' && job.conversationId) {
          const key = `study-guide-chat-job-results:${user.id}`;
          const pending = JSON.parse(localStorage.getItem(key) ?? '[]') as unknown[];
          localStorage.setItem(key, JSON.stringify([...pending, job].slice(-20)));
        }
        window.dispatchEvent(new CustomEvent('study-guide-job', { detail: job }));
      } catch { /* ignora evento SSE malformado, luồng reconnect sẽ gửi trạng thái mới */ }
    };
    source.addEventListener('job', onJob as EventListener);
    return () => { source.removeEventListener('job', onJob as EventListener); source.close(); };
  }, [user?.id]);

  return (
    <div className={isChatHome ? 'flex h-dvh flex-col overflow-hidden' : 'flex min-h-dvh flex-col'}>
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded focus:bg-white focus:px-3 focus:py-2">
        Bỏ qua tới nội dung chính
      </a>
      <header className="z-30 shrink-0 border-b border-teal-900/10 bg-white/95 backdrop-blur">
        <div className="flex w-full items-center justify-between gap-4 px-4 py-3 sm:px-6 lg:px-8">
          <div className="flex min-w-0 items-center gap-2">
            {user && <button type="button" aria-label="Mở thanh bên" aria-expanded={sidebarOpen} onClick={() => setSidebarOpen((open) => !open)} className="rounded-xl p-2 text-slate-600 hover:bg-slate-100 md:hidden">☰</button>}
            <Link to="/" className="flex min-w-0 items-center gap-3 text-teal-950">
              <TutorIcon className="h-11 w-11" />
              <span className="min-w-0">
                <span className="block truncate text-lg font-bold leading-5">AI Study Guide</span>
                <span className="hidden text-xs text-slate-500 sm:block">Học thông minh hơn mỗi ngày</span>
              </span>
            </Link>
          </div>
          {user && (
            <details className="group relative shrink-0">
              <summary className="flex cursor-pointer list-none items-center gap-2 rounded-xl px-3 py-2 text-sm font-semibold text-slate-700 transition hover:bg-slate-100 [&::-webkit-details-marker]:hidden">
                <span className="max-w-40 truncate sm:max-w-64">{user.displayName}</span>
                <svg aria-hidden viewBox="0 0 20 20" fill="currentColor" className="h-4 w-4 text-slate-400 transition group-open:rotate-180"><path fillRule="evenodd" d="M5.23 7.21a.75.75 0 0 1 1.06.02L10 11.168l3.71-3.938a.75.75 0 1 1 1.09 1.03l-4.25 4.5a.75.75 0 0 1-1.09 0l-4.25-4.5a.75.75 0 0 1 .02-1.05Z" clipRule="evenodd" /></svg>
              </summary>
              <div className="absolute right-0 top-full z-40 mt-2 w-56 rounded-2xl border border-slate-200 bg-white p-2 shadow-xl">
                <Link to="/settings" onClick={(event) => event.currentTarget.closest('details')?.removeAttribute('open')} className="block rounded-xl px-3 py-2.5 text-sm text-slate-700 hover:bg-teal-50">Cài đặt hồ sơ</Link>
                <button type="button" className="block w-full rounded-xl px-3 py-2.5 text-left text-sm text-slate-700 hover:bg-rose-50 hover:text-rose-800" onClick={(event) => { event.currentTarget.closest('details')?.removeAttribute('open'); logout.mutate(undefined, { onSettled: () => navigate('/login', { replace: true }) }); }} disabled={logout.isPending}>Đăng xuất</button>
              </div>
            </details>
          )}
        </div>
      </header>

      {user ? (
        <div className="relative flex min-h-0 flex-1 overflow-hidden">
          {sidebarOpen && <button type="button" aria-label="Đóng thanh bên" className="absolute inset-0 z-10 bg-slate-900/20 md:hidden" onClick={() => setSidebarOpen(false)} />}
          <aside className={`${sidebarOpen ? 'flex' : 'hidden'} absolute inset-y-0 left-0 z-20 w-72 flex-col border-r border-teal-900/10 bg-gradient-to-b from-[#eff9f7] to-[#f5fbfa] p-4 md:relative md:flex`}>
            <Link to="/?new=1" onClick={() => setSidebarOpen(false)} className="flex min-h-11 shrink-0 items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-teal-600 to-emerald-600 px-4 text-sm font-semibold text-white shadow-sm transition hover:brightness-105">
              <span className="text-lg leading-none">＋</span> Cuộc trò chuyện mới
            </Link>
            <ConversationHistory userId={user.id} onNavigate={() => setSidebarOpen(false)} />
            <AppNavigation onNavigate={() => setSidebarOpen(false)} />
          </aside>
          <main id="main" className={isChatHome ? 'min-w-0 flex-1 overflow-hidden' : 'min-w-0 flex-1 overflow-y-auto bg-[#f5f9fa] px-4 py-5 sm:px-6 lg:px-8 lg:py-7'}>
            <Outlet />
          </main>
        </div>
      ) : (
        <main id="main" className="mx-auto w-full max-w-5xl flex-1 px-4 py-8 sm:px-6"><Outlet /></main>
      )}

      {!isChatHome && (
        <footer className="shrink-0 border-t border-teal-900/10 bg-white">
          <div className="flex flex-wrap gap-x-4 gap-y-1 px-4 py-3 text-xs text-slate-500 sm:px-6 lg:px-8">
            <span>AI Study Guide giúp em tự học, không thay thế thầy cô và không đưa đáp án.</span>
            <Link to="/privacy" className="font-medium text-teal-800 underline">Quyền riêng tư</Link>
          </div>
        </footer>
      )}
    </div>
  );
}
