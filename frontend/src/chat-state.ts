import { CHAT_LIMITS, MESSAGE_ROLE, MESSAGE_TYPE } from './constants';
import { activeDraft } from './response-model';
import { canConfirm } from './business-flow';
import type {
  ChatConfig,
  ChatMessage,
  HistoryPage,
  OpenResponse,
  PostResponse,
  SendInput,
  SendPayload,
  TaskDraft,
} from './types';

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
    message: string,
    public readonly retryable: boolean,
  ) {
    super(message);
  }
}

export interface ChatApi {
  create(): Promise<OpenResponse>;
  post(chatId: string, payload: SendPayload): Promise<PostResponse>;
  history(chatId: string, before: string | null): Promise<HistoryPage>;
  close(chatId: string): Promise<void>;
}

export type PendingTurn = {
  payload: SendPayload;
  status: 'sending' | 'waiting' | 'failed';
  error?: string;
};
export type ChatState = {
  open: boolean;
  status: 'closed' | 'opening' | 'ready' | 'error';
  chatId: string | null;
  messages: ChatMessage[];
  pending: PendingTurn | null;
  nextCursor: string | null;
  hasMore: boolean;
  loadingHistory: boolean;
  error: string | null;
  config: ChatConfig;
  confirmation: TaskDraft | null;
};

function initialState(): ChatState {
  return {
    open: false,
    status: 'closed',
    chatId: null,
    messages: [],
    pending: null,
    nextCursor: null,
    hasMore: true,
    loadingHistory: false,
    confirmation: null,
    error: null,
    config: {
      image_enabled: true,
      image_limit_bytes: CHAT_LIMITS.IMAGE_BYTES,
      text_limit: CHAT_LIMITS.TEXT,
    },
  };
}

function mergeMessages(current: ChatMessage[], incoming: ChatMessage[]): ChatMessage[] {
  const merged = [...current];
  for (const item of incoming) {
    const index = merged.findIndex(
      (existing) =>
        existing.message_id === item.message_id ||
        (item.role === MESSAGE_ROLE.USER &&
          item.client_msg_id &&
          existing.role === MESSAGE_ROLE.USER &&
          existing.client_msg_id === item.client_msg_id),
    );
    const prior = index >= 0 ? merged[index] : undefined;
    const updated: ChatMessage = {
      ...item,
      delivery: 'sent',
      local_image: item.local_image || prior?.local_image,
    };
    if (index >= 0) merged[index] = updated;
    else merged.push(updated);
  }
  return merged.sort((a, b) => a.sequence - b.sequence || a.message_id.localeCompare(b.message_id));
}

const errorText = (error: unknown) =>
  error instanceof ApiError
    ? error.message
    : 'Chưa nhận được phản hồi. Bạn có thể thử lại cùng tin nhắn.';

/** Owns one UI session. A generation fences every asynchronous response. */
export class ChatController {
  private state: ChatState = initialState();
  private generation = 0;
  private handedOff = new Set<string>();
  private listeners = new Set<() => void>();

  constructor(private readonly api: ChatApi) {}

  getSnapshot = (): ChatState => this.state;
  subscribe = (listener: () => void) => {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  };
  private update(patch: Partial<ChatState>) {
    this.state = { ...this.state, ...patch };
    this.listeners.forEach((listener) => listener());
  }
  private current(generation: number, chatId?: string) {
    return (
      this.generation === generation && this.state.open && (!chatId || this.state.chatId === chatId)
    );
  }

  async open(): Promise<void> {
    if (this.state.open && this.state.status !== 'error') return;
    const generation = ++this.generation;
    this.handedOff.clear();
    this.state = { ...initialState(), open: true, status: 'opening' };
    this.update({});
    try {
      const result = await this.api.create();
      if (!this.current(generation)) {
        // A closed popup must not leave a newly created late session active.
        await this.api.close(result.chat_id).catch(() => undefined);
        return;
      }
      this.update({
        chatId: result.chat_id,
        status: 'ready',
        messages: mergeMessages([], result.messages),
        config: { ...this.state.config, ...result.config },
      });
    } catch (error) {
      if (this.current(generation))
        this.update({
          status: 'error',
          error:
            error instanceof ApiError
              ? error.message
              : 'Không kết nối được Sami. Kiểm tra Chat Service rồi thử lại.',
        });
    }
  }

  async close(): Promise<void> {
    const chatId = this.state.chatId;
    const generation = ++this.generation;
    this.handedOff.clear();
    this.state = initialState();
    this.update({});
    if (chatId) {
      try {
        await this.api.close(chatId);
      } catch {
        if (this.generation === generation)
          this.update({
            error: 'Đã đóng cửa sổ. Chưa xác nhận được việc kết thúc phiên trên máy chủ.',
          });
      }
    }
  }

  async send(input: SendInput, localImage?: string): Promise<void> {
    if (!this.state.chatId || this.state.status !== 'ready' || this.state.pending) return;
    if (
      input.type !== MESSAGE_TYPE.ACTION &&
      (input.text?.length || 0) > Math.min(CHAT_LIMITS.TEXT, this.state.config.text_limit)
    ) {
      this.update({
        error: `Tin nhắn tối đa ${Math.min(CHAT_LIMITS.TEXT, this.state.config.text_limit)} ký tự.`,
      });
      return;
    }
    if (input.type === MESSAGE_TYPE.IMAGE && !this.state.config.image_enabled) {
      this.update({ error: 'Phiên này chưa hỗ trợ gửi ảnh.' });
      return;
    }
    // A form edit sends only its typed changes, preserving the exact retry payload.
    const wireInput: SendInput =
      input.type === MESSAGE_TYPE.ACTION
        ? { type: MESSAGE_TYPE.ACTION, action: input.action }
        : input;
    const payload = structuredClone({
      ...wireInput,
      client_msg_id: crypto.randomUUID(),
      language: 'vi' as const,
    });
    if (payload.image) Object.freeze(payload.image);
    if (payload.action) Object.freeze(payload.action.changes);
    if (payload.action) Object.freeze(payload.action);
    Object.freeze(payload);
    const optimistic: ChatMessage = {
      message_id: `local-${payload.client_msg_id}`,
      client_msg_id: payload.client_msg_id,
      sequence: Number.MAX_SAFE_INTEGER,
      role: MESSAGE_ROLE.USER,
      created_at: new Date().toISOString(),
      text: input.type === MESSAGE_TYPE.ACTION ? 'Cập nhật phiếu' : input.text,
      attachment: input.image ? { media_type: input.image.media_type } : undefined,
      local_image: localImage,
      delivery: 'sending',
    };
    this.update({
      messages: [...this.state.messages, optimistic],
      pending: { payload, status: 'sending' },
      error: null,
    });
    await this.deliver(payload);
  }

  returnToChat = () => this.update({ confirmation: null });

  openConfirmation = () => {
    const draft = activeDraft(this.state.messages);
    if (this.state.open && !this.state.pending && canConfirm(draft))
      this.update({ confirmation: structuredClone(draft) });
  };

  async retry(): Promise<void> {
    const pending = this.state.pending;
    if (!pending || pending.status === 'sending') return;
    this.update({
      pending: { payload: pending.payload, status: 'sending' },
      error: null,
      messages: this.state.messages.map((item) =>
        item.client_msg_id === pending.payload.client_msg_id
          ? { ...item, delivery: 'sending' }
          : item,
      ),
    });
    await this.deliver(pending.payload);
  }

  private async deliver(payload: SendPayload): Promise<void> {
    const chatId = this.state.chatId;
    if (!chatId) return;
    const generation = this.generation;
    try {
      const result = await this.api.post(chatId, payload);
      if (!this.current(generation, chatId)) return;
      const messages = mergeMessages(this.state.messages, result.messages);
      const draft = activeDraft(messages);
      const previous = activeDraft(this.state.messages);
      const key = draft ? `${draft.draft_id}:${draft.version}` : '';
      const previousKey = previous ? `${previous.draft_id}:${previous.version}` : '';
      const handoff =
        canConfirm(draft) &&
        !this.handedOff.has(key) &&
        (key !== previousKey || !canConfirm(previous));
      if (handoff) this.handedOff.add(key);
      const editingTransfer =
        payload.type === MESSAGE_TYPE.ACTION &&
        this.state.confirmation?.task_type === 'transfer.domestic' &&
        draft?.task_type === 'transfer.domestic' &&
        draft.draft_id === this.state.confirmation.draft_id;
      this.update({
        messages,
        confirmation: handoff || editingTransfer ? structuredClone(draft) : null,
        pending: null,
        error: null,
      });
    } catch (error) {
      if (!this.current(generation, chatId)) return;
      const waiting =
        error instanceof ApiError && error.status === 409 && error.code === 'TURN_IN_PROGRESS';
      const retryable = !(error instanceof ApiError) || error.retryable;
      const status = waiting ? 'waiting' : 'failed';
      this.update({
        messages: this.state.messages.map((item) =>
          item.client_msg_id === payload.client_msg_id ? { ...item, delivery: status } : item,
        ),
        pending: retryable ? { payload, status, error: errorText(error) } : null,
        error: retryable ? null : errorText(error),
      });
    }
  }

  async loadHistory(): Promise<void> {
    const { chatId, nextCursor, hasMore, loadingHistory } = this.state;
    if (!chatId || !hasMore || loadingHistory) return;
    const generation = this.generation;
    this.update({ loadingHistory: true, error: null });
    try {
      const result = await this.api.history(chatId, nextCursor);
      if (!this.current(generation, chatId)) return;
      this.update({
        messages: mergeMessages(this.state.messages, result.items),
        nextCursor: result.next_cursor,
        hasMore: result.has_more,
        loadingHistory: false,
      });
    } catch (error) {
      if (this.current(generation, chatId))
        this.update({
          loadingHistory: false,
          error:
            error instanceof ApiError ? error.message : 'Chưa tải được tin cũ. Bạn có thể thử lại.',
        });
    }
  }
}
