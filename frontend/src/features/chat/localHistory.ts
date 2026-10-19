export type LocalMessage = { id: string; sender: 'STUDENT' | 'TUTOR'; body: string; createdAt: string };
export type LocalConversation = { id: string; title: string; messages: LocalMessage[]; createdAt: string; updatedAt: string };
export type ChatStore = { activeId: string | null; conversations: LocalConversation[] };

export const CHAT_HISTORY_EVENT = 'study-guide:chat-history-changed';

export function newId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

export function newConversation(): LocalConversation {
  const now = new Date().toISOString();
  return { id: newId(), title: 'Cuộc trò chuyện mới', messages: [], createdAt: now, updatedAt: now };
}

export function loadChatStore(storeKey: string): ChatStore {
  try {
    const value: unknown = JSON.parse(localStorage.getItem(storeKey) ?? '[]');
    if (Array.isArray(value)) {
      const messages = value as LocalMessage[];
      if (messages.length === 0) return { activeId: null, conversations: [] };
      const firstQuestion = messages.find((message) => message.sender === 'STUDENT')?.body ?? '';
      const now = new Date().toISOString();
      const legacy: LocalConversation = {
        id: newId(), title: firstQuestion.slice(0, 48) || 'Cuộc trò chuyện cũ', messages,
        createdAt: messages[0]?.createdAt ?? now, updatedAt: messages.at(-1)?.createdAt ?? now,
      };
      return { activeId: legacy.id, conversations: [legacy] };
    }
    if (value && typeof value === 'object' && 'conversations' in value && Array.isArray(value.conversations)) {
      const saved = value as ChatStore;
      const activeId = saved.conversations.some((conversation) => conversation.id === saved.activeId)
        ? saved.activeId : saved.conversations[0]?.id ?? null;
      return { activeId, conversations: saved.conversations };
    }
    return { activeId: null, conversations: [] };
  } catch {
    return { activeId: null, conversations: [] };
  }
}

export function saveChatStore(storeKey: string, store: ChatStore, source: 'dashboard' | 'sidebar' = 'dashboard') {
  localStorage.setItem(storeKey, JSON.stringify(store));
  window.dispatchEvent(new CustomEvent(CHAT_HISTORY_EVENT, { detail: { storeKey, source } }));
}
