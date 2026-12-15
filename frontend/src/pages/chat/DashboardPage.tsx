import { ArrowUp, Ellipsis } from 'lucide';
import { Feather, ListTree, PenLine, Sparkles } from 'lucide-react';
import { Enter, useMessageEnter } from '../../components/motion/gsapMotion';
import { MorphingIcon } from '../../components/motion/MorphingIcon';
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router';
import { MarkdownContent } from '../../components/common/MarkdownContent';
import { Reveal } from '../../components/motion/Reveal';
import SplitText from '../../components/motion/SplitText';
import { TutorIcon } from '../../components/common/TutorIcon';
import { Button, InputGroup, InputGroupAddon, InputGroupTextarea } from '../../components/ui';
import { useMe } from '../../features/auth/api';
import { useSendGeneralMessage } from '../../features/chat/api';
import { CHAT_HISTORY_EVENT, loadChatStore, newConversation, newId, saveChatStore, type ChatStore, type LocalMessage } from '../../features/chat/localHistory';

const SUGGESTIONS = [
  { text: 'Làm sao để nhận ra biện pháp tu từ?', icon: Sparkles },
  { text: 'Hướng dẫn em viết đoạn văn nghị luận', icon: PenLine },
  { text: 'Cách cảm nhận một khổ thơ', icon: Feather },
  { text: 'Giúp em lập dàn ý bài văn kể chuyện', icon: ListTree },
];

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
  const messageListRef = useRef<HTMLUListElement>(null);
  useMessageEnter(messageListRef, activeConversation?.id, messages.length);

  useEffect(() => {
    if (activeStoreKey !== storeKey) return;
    saveChatStore(storeKey, chatStore);
    const conversation = conversationRef.current;
    if (conversation && messages.length > 0) {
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
    <div className="relative flex h-full min-h-0 w-full overflow-hidden bg-surface">
      <section className="relative flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden bg-surface">
        <div className="flex h-[4.5rem] shrink-0 items-center justify-between border-b border-hairline bg-surface/95 px-4 backdrop-blur md:px-6">
          <div className="flex items-center gap-2">
            <TutorIcon className="h-11 w-11" />
            <span>
              <span className="block text-sm font-semibold text-gray-900">Trợ giảng Ngữ văn</span>
              <span className="hidden text-xs text-gray-500 sm:block">Đọc hiểu, tiếng Việt và tập làm văn cho học sinh lớp 6–9</span>
            </span>
          </div>
          <span className="hidden rounded-full bg-accent-700/10 px-3 py-1 text-xs font-semibold text-accent-800 sm:block">Ngữ văn</span>
        </div>

        <div ref={conversationRef} className="min-h-0 flex-1 overflow-y-auto overscroll-contain bg-gray-100">
          {messages.length === 0 ? (
            <div className="mx-auto flex w-full max-w-3xl flex-col items-center px-5 py-10 text-center sm:px-8 sm:py-14">
              <Reveal>
                <span className="flex h-24 w-24 items-center justify-center rounded-[28px] bg-surface shadow-apple">
                  <TutorIcon className="h-20 w-20" />
                </span>
              </Reveal>
              <SplitText
                tag="h1"
                text="Hôm nay em muốn học gì?"
                className="mt-6 text-2xl font-semibold tracking-tight text-gray-900 sm:text-3xl"
                splitType="words"
                trigger="load"
                delay={70}
                duration={0.6}
                from={{ opacity: 0, y: 18 }}
                to={{ opacity: 1, y: 0 }}
              />
              <p className="mt-3 max-w-xl text-sm leading-6 text-gray-600">Đặt câu hỏi về môn Ngữ văn. Không cần tải bài tập lên — trợ giảng sẽ cùng em tìm hiểu từng bước.</p>
              <div className="mt-8 grid w-full gap-3 text-left sm:grid-cols-2">
                {SUGGESTIONS.map(({ text, icon: Icon }, index) => (
                  <Reveal key={text} index={index + 1} className="h-full">
                    <button type="button" onClick={() => setDraft(text)} className="surface group flex h-full w-full items-center gap-3 px-4 py-4 text-sm font-medium text-gray-700 transition hover:-translate-y-0.5 hover:border-accent-400 hover:text-accent-900">
                      <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-accent-700/10 text-accent-700 transition duration-200 ease-apple group-hover:bg-accent-700 group-hover:text-white">
                        <Icon aria-hidden className="h-5 w-5" />
                      </span>
                      {text}
                    </button>
                  </Reveal>
                ))}
              </div>
            </div>
          ) : (
            <ul ref={messageListRef} className="flex w-full flex-col gap-8 px-5 py-8 sm:px-8 lg:px-12" aria-live="polite">
              {messages.map((message) => {
                const mine = message.sender === 'STUDENT';
                return <li key={message.id} data-message data-mine={mine} className={`flex gap-3 ${mine ? 'justify-end' : 'justify-start'}`}>
                  {!mine && <TutorIcon className="mt-0.5 h-10 w-10" />}
                  <div className={`${mine ? 'max-w-[85%] rounded-[22px] rounded-br-md bg-accent-700 px-4 py-2.5 text-white' : 'w-full min-w-0 rounded-[22px] rounded-bl-md bg-surface px-5 py-3 text-gray-900 shadow-apple'} overflow-hidden text-[15px] leading-7`}>
                    {mine ? <p className="whitespace-pre-wrap">{message.body}</p> : <MarkdownContent content={message.body} />}
                  </div>
                </li>;
              })}
              {(send.isPending || pendingJobId) && <Enter as="li" preset="rise" delay={0.15} className="flex items-center gap-3 text-sm text-gray-500"><TutorIcon className="h-10 w-10" /><span className="animate-pulse">Trợ giảng đang suy nghĩ…</span></Enter>}
            </ul>
          )}
        </div>

        <div className="w-full shrink-0 border-t border-hairline bg-surface/95 px-4 pb-3 pt-3 backdrop-blur sm:px-6">
          <div className="w-full">
            {(send.isError || jobError) && <p role="alert" className="mb-2 rounded-lg bg-[#ff3b30]/10 px-3 py-2 text-sm text-[#b3261e] dark:text-[#ff8a80]">{jobError || send.error?.message}</p>}
            <form onSubmit={onSubmit} className="contents">
              <InputGroup className="glass flex-nowrap items-end rounded-xl border-hairline p-2 shadow-apple">
              <InputGroupTextarea aria-label="Tin nhắn cho trợ giảng" placeholder="Hỏi về môn Ngữ văn" value={draft} maxLength={2000} rows={1} disabled={send.isPending || Boolean(pendingJobId)} onChange={(event) => setDraft(event.target.value)} onKeyDown={(event) => { if (event.key === 'Enter' && !event.shiftKey) { event.preventDefault(); event.currentTarget.form?.requestSubmit(); } }} className="max-h-40 min-h-10 w-auto leading-6 disabled:cursor-wait disabled:opacity-60" />
              <InputGroupAddon align="inline-end" className="p-0">
                <Button type="submit" aria-label="Gửi tin nhắn" disabled={!draft.trim() || send.isPending || Boolean(pendingJobId)} size="icon" className="shrink-0 p-0"><MorphingIcon icon={send.isPending || pendingJobId ? Ellipsis : ArrowUp} size={20} strokeWidth={2.25} /></Button>
              </InputGroupAddon>
              </InputGroup>
            </form>
            <p className="mt-2 text-center text-[11px] text-gray-400">AI có thể mắc lỗi. Em hãy kiểm tra lại thông tin quan trọng.</p>
          </div>
        </div>
      </section>
    </div>
  );
}
