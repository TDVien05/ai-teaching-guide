import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router';
import { MarkdownContent } from '../components/MarkdownContent';
import { TutorIcon } from '../components/TutorIcon';
import { Button } from '../components/ui';
import { useMe } from '../features/auth/api';
import { useSendGeneralMessage } from '../features/chat/api';
import { CHAT_HISTORY_EVENT, loadChatStore, newConversation, newId, saveChatStore, type ChatStore, type LocalMessage } from '../features/chat/localHistory';

export function DashboardPage() {
  const me = useMe();
  const send = useSendGeneralMessage();
  const [searchParams, setSearchParams] = useSearchParams();
  const storeKey = `study-guide-general-chat:${me.data?.id ?? 'guest'}`;
  const [chatStore, setChatStore] = useState<ChatStore>(() => loadChatStore(storeKey));
  const [activeStoreKey, setActiveStoreKey] = useState(storeKey);
  const [draft, setDraft] = useState('');
  const [pendingJobId, setPendingJobId] = useState<string | null>(null);
  const [jobError, setJobError] = useState('');
  const completedJobs = useRef(new Set<string>());
  const conversationRef = useRef<HTMLDivElement>(null);
  const activeConversation = chatStore.conversations.find((conversation) => conversation.id === chatStore.activeId);
  const messages = activeConversation?.messages ?? [];

  useEffect(() => {
    if (activeStoreKey !== storeKey) return;
    saveChatStore(storeKey, chatStore);
    const conversation = conversationRef.current;
    if (conversation) {
      if (typeof conversation.scrollTo === 'function') {
        conversation.scrollTo({ top: conversation.scrollHeight, behavior: 'smooth' });
      } else {
        conversation.scrollTop = conversation.scrollHeight;
      }
    }
  }, [chatStore, storeKey, activeStoreKey]);

  useEffect(() => {
    setChatStore(loadChatStore(storeKey));
    setActiveStoreKey(storeKey);
  }, [storeKey]);

  useEffect(() => {
    const apply = (job: { jobId?: string; conversationId?: string; type?: string; status?: string; body?: string; createdAt?: string; message?: string }) => {
      if (job.type !== 'CHAT' || !job.jobId || completedJobs.current.has(job.jobId)) return;
      if (job.status !== 'SUCCEEDED' && job.status !== 'FAILED') return;
      completedJobs.current.add(job.jobId);
      try {
        const key = `study-guide-chat-job-results:${me.data?.id ?? 'guest'}`;
        const saved = JSON.parse(localStorage.getItem(key) ?? '[]') as typeof job[];
        localStorage.setItem(key, JSON.stringify(saved.filter((item) => item.jobId !== job.jobId)));
      } catch { /* ignore local cache errors */ }
      setPendingJobId((id) => id === job.jobId ? null : id);
      if (job.status === 'FAILED') { setJobError(job.message ?? 'Trợ giảng chưa trả lời được. Em thử lại nhé.'); return; }
      if (!job.conversationId || !job.body) return;
      const createdAt = job.createdAt ?? new Date().toISOString();
      setChatStore((current) => ({ ...current, conversations: current.conversations.map((conversation) =>
        conversation.id === job.conversationId
          ? { ...conversation, messages: [...conversation.messages, { id: job.jobId!, sender: 'TUTOR', body: job.body!, createdAt }], updatedAt: createdAt }
          : conversation) }));
    };
    const onJob = (event: Event) => apply((event as CustomEvent).detail);
    window.addEventListener('study-guide-job', onJob);
    try {
      const key = `study-guide-chat-job-results:${me.data?.id ?? 'guest'}`;
      (JSON.parse(localStorage.getItem(key) ?? '[]') as Parameters<typeof apply>[0][]).forEach(apply);
      localStorage.removeItem(key);
    } catch { /* ignore invalid local cache */ }
    return () => window.removeEventListener('study-guide-job', onJob);
  }, [me.data?.id]);

  useEffect(() => {
    function refreshAfterSidebarAction(event: Event) {
      const detail = (event as CustomEvent<{ storeKey: string; source: string }>).detail;
      if (detail?.storeKey === storeKey && detail.source === 'sidebar') setChatStore(loadChatStore(storeKey));
    }
    window.addEventListener(CHAT_HISTORY_EVENT, refreshAfterSidebarAction);
    return () => window.removeEventListener(CHAT_HISTORY_EVENT, refreshAfterSidebarAction);
  }, [storeKey]);

  useEffect(() => {
    const requestedId = searchParams.get('conversation');
    if (requestedId && chatStore.conversations.some((conversation) => conversation.id === requestedId)) {
      setChatStore((current) => current.activeId === requestedId ? current : { ...current, activeId: requestedId });
    }
    if (searchParams.get('new') === '1') {
      startNewConversation();
      setSearchParams({}, { replace: true });
    }
  }, [searchParams, setSearchParams, chatStore.conversations, chatStore.activeId]);

  function startNewConversation() {
    setDraft('');
    if (!send.isPending) send.reset();
    if (!activeConversation || activeConversation.messages.length === 0) return;
    const conversation = newConversation();
    setChatStore((current) => ({ activeId: conversation.id, conversations: [conversation, ...current.conversations] }));
  }

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    const message = draft.trim();
    if (!message || send.isPending || pendingJobId) return;
    const history = messages.map((item) => ({ role: item.sender, content: item.body }));
    const studentMessage: LocalMessage = { id: newId(), sender: 'STUDENT', body: message, createdAt: new Date().toISOString() };
    const conversationId = activeConversation?.id ?? newId();
    setChatStore((current) => {
      const target = current.conversations.find((conversation) => conversation.id === conversationId)
        ?? { ...newConversation(), id: conversationId };
      const isNew = !current.conversations.some((conversation) => conversation.id === conversationId);
      const title = target.messages.length === 0 ? message.slice(0, 48) : target.title;
      const updated = { ...target, title: title || 'Cuộc trò chuyện mới', messages: [...target.messages, studentMessage], updatedAt: studentMessage.createdAt };
      return {
        activeId: conversationId,
        conversations: isNew ? [updated, ...current.conversations] : current.conversations.map((conversation) => conversation.id === conversationId ? updated : conversation),
      };
    });
    setDraft('');
    setJobError('');
    send.mutate({ message, history, conversationId }, {
      onSuccess: ({ jobId }) => setPendingJobId(completedJobs.current.has(jobId) ? null : jobId),
    });
  }

  return (
    <div className="relative flex h-full min-h-0 w-full overflow-hidden bg-white">
      <section className="relative flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden bg-white">
        <div className="flex h-[4.5rem] shrink-0 items-center justify-between border-b border-teal-900/10 bg-white/95 px-4 backdrop-blur md:px-6">
          <div className="flex items-center gap-2">
            <TutorIcon className="h-11 w-11" />
            <span>
              <span className="block text-sm font-bold text-slate-900">Trợ giảng AI</span>
              <span className="hidden text-xs text-slate-500 sm:block">Giải thích, hướng dẫn và đồng hành cùng em trong hành trình học tập</span>
            </span>
          </div>
          <span className="hidden rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700 sm:block">Học tập</span>
        </div>

        <div ref={conversationRef} className="min-h-0 flex-1 overflow-y-auto overscroll-contain bg-gradient-to-b from-[#f5fafb] to-white">
          {messages.length === 0 ? (
            <div className="w-full px-5 py-12 text-left sm:px-8 lg:px-12">
              <div className="mb-5"><TutorIcon className="h-16 w-16" /></div>
              <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Hôm nay em muốn học gì?</h1>
              <p className="mt-3 text-sm leading-6 text-slate-500">Đặt câu hỏi về bất kỳ môn học nào. Không cần tải bài tập lên — trợ giảng sẽ cùng em tìm hiểu từng bước.</p>
              <div className="mt-7 grid gap-2 text-left sm:grid-cols-2">
                {['Giải thích giúp em cách giải phương trình', 'Vì sao có ngày và đêm?', 'Hướng dẫn em viết đoạn văn nghị luận', 'Cho em vài bài tập về phân số'].map((suggestion) => (
                  <button key={suggestion} type="button" onClick={() => setDraft(suggestion)} className="rounded-xl border border-slate-200 px-4 py-3 text-sm text-slate-600 hover:border-slate-300 hover:bg-slate-50">{suggestion}</button>
                ))}
              </div>
            </div>
          ) : (
            <ul className="flex w-full flex-col gap-8 px-5 py-8 sm:px-8 lg:px-12" aria-live="polite">
              {messages.map((message) => {
                const mine = message.sender === 'STUDENT';
                return <li key={message.id} className={`flex gap-3 ${mine ? 'justify-end' : 'justify-start'}`}>
                  {!mine && <TutorIcon className="mt-0.5 h-10 w-10" />}
                  <div className={`${mine ? 'max-w-[85%] rounded-[1.4rem] border border-slate-200/80 bg-white px-5 py-3 shadow-sm' : 'w-full min-w-0 rounded-2xl border border-slate-100 bg-white/90 px-5 py-3 shadow-sm'} overflow-hidden text-[15px] leading-7 text-slate-800`}>
                    {mine ? <p className="whitespace-pre-wrap">{message.body}</p> : <MarkdownContent content={message.body} />}
                  </div>
                </li>;
              })}
              {(send.isPending || pendingJobId) && <li className="flex items-center gap-3 text-sm text-slate-500"><TutorIcon className="h-10 w-10" /><span className="animate-pulse">Trợ giảng đang suy nghĩ…</span></li>}
            </ul>
          )}
        </div>

        <div className="w-full shrink-0 border-t border-slate-100 bg-white/95 px-4 pb-3 pt-3 backdrop-blur sm:px-6">
          <div className="w-full">
            {(send.isError || jobError) && <p role="alert" className="mb-2 rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-800">{jobError || send.error?.message}</p>}
            <form onSubmit={onSubmit} className="chat-composer flex items-end gap-2 rounded-[1.6rem] border border-slate-200 bg-white p-2 shadow-[0_8px_30px_-14px_rgba(15,23,42,0.35)] transition">
              <textarea aria-label="Tin nhắn cho trợ giảng" placeholder="Hỏi bất cứ điều gì" value={draft} maxLength={2000} rows={1} disabled={send.isPending || Boolean(pendingJobId)} onChange={(event) => setDraft(event.target.value)} onKeyDown={(event) => { if (event.key === 'Enter' && !event.shiftKey) { event.preventDefault(); event.currentTarget.form?.requestSubmit(); } }} className="max-h-40 min-h-10 flex-1 resize-y border-0 bg-transparent px-3 py-2.5 text-base leading-6 text-slate-900 outline-none placeholder:text-slate-400 disabled:cursor-wait disabled:opacity-60" />
              <Button type="submit" aria-label="Gửi tin nhắn" disabled={!draft.trim() || send.isPending || Boolean(pendingJobId)} className="h-10 min-h-10 w-10 rounded-full p-0">↑</Button>
            </form>
            <p className="mt-2 text-center text-[11px] text-slate-400">AI có thể mắc lỗi. Em hãy kiểm tra lại thông tin quan trọng.</p>
          </div>
        </div>
      </section>
    </div>
  );
}
