import { CHAT_ERROR_CODE } from './error-codes';
import { compareMessages } from './message-order';
import { CHAT_LIMITS, MESSAGE_ROLE, MESSAGE_TYPE } from './constants';
import { activeDraft } from './response-model';
import { canConfirm } from './business-flow';
import type {
  EditDraftInput, EditDraftPayload, ResultPayload,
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
  editDraft(chatId: string, draftId: string, payload: EditDraftPayload): Promise<PostResponse>;
  syncTransactionResult(chatId: string, draftId: string, payload: ResultPayload): Promise<PostResponse>;
  history(chatId: string, before: string | null): Promise<HistoryPage>;
  close(chatId: string): Promise<void>;
}

export type PendingOperation =
  | { operation: 'message'; payload: SendPayload }
  | { operation: 'edit'; draftId: string; payload: EditDraftPayload }
  | { operation: 'result'; draftId: string; payload: ResultPayload };
export type PendingTurn = PendingOperation & {
  status: 'sending' | 'waiting' | 'failed';
  error?: string;
};
export type ChatState = {
  simulating: boolean;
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
    simulating: false,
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
      imageEnabled: true,
      imageLimitBytes: CHAT_LIMITS.IMAGE_BYTES,
      textLimit: CHAT_LIMITS.TEXT,
    },
  };
}

function mergeMessages(current: ChatMessage[], incoming: ChatMessage[]): ChatMessage[] {
  const merged = [...current];
  for (const item of incoming) {
    const index = merged.findIndex(existing => existing.messageId === item.messageId);
    const prior = index >= 0 ? merged[index] : undefined;
    const updated: ChatMessage = {
      ...item,
      delivery: 'sent',
      localImage: item.localImage || prior?.localImage,
    };
    if (index >= 0) merged[index] = updated;
    else merged.push(updated);
  }
  return merged.sort((a, b) => {
    const pendingA = a.delivery === 'sent' ? 0 : 1;
    const pendingB = b.delivery === 'sent' ? 0 : 1;
    return pendingA - pendingB || compareMessages(a, b);
  });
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
        await this.api.close(result.chatId).catch(() => undefined);
        return;
      }
      this.update({
        chatId: result.chatId,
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
      (input.text?.length || 0) > Math.min(CHAT_LIMITS.TEXT, this.state.config.textLimit)
    ) {
      this.update({
        error: `Tin nhắn tối đa ${Math.min(CHAT_LIMITS.TEXT, this.state.config.textLimit)} ký tự.`,
      });
      return;
    }
    if (input.type === MESSAGE_TYPE.IMAGE && !this.state.config.imageEnabled) {
      this.update({ error: 'Phiên này chưa hỗ trợ gửi ảnh.' });
      return;
    }
    const payload = structuredClone({ ...input, clientMessageId: crypto.randomUUID() });
    if (payload.image) Object.freeze(payload.image);
    Object.freeze(payload);
    const optimistic: ChatMessage = {
      messageId: payload.clientMessageId,
      role: MESSAGE_ROLE.USER,
      createdAt: new Date().toISOString(),
      text: input.text,
      attachment: input.image ? { mediaType: input.image.mediaType } : undefined,
      localImage: localImage,
      delivery: 'sending',
    };
    this.update({
      messages: [...this.state.messages, optimistic],
      pending: { operation: 'message', payload, status: 'sending' },
      error: null,
    });
    await this.deliver({ operation: 'message', payload });
  }

  async editDraft(input: EditDraftInput): Promise<void> {
    if (!this.state.chatId || this.state.pending || this.state.status !== 'ready') return;
    const operation: PendingOperation = { operation: 'edit', draftId: input.draftId, payload: structuredClone({ requestId: crypto.randomUUID(), version: input.version, changes: input.changes }) };
    this.update({ pending: { ...operation, status: 'sending' }, error: null });
    await this.deliver(operation);
  }

  async syncTransactionResult(draftId: string, executedVersion: number, transactionId: string, status: 'SUCCEEDED' | 'FAILED' = 'SUCCEEDED'): Promise<void> {
    if (!this.state.chatId || this.state.pending) return;
    const operation: PendingOperation = { operation: 'result', draftId, payload: { requestId: crypto.randomUUID(), executedVersion, transactionId, status } };
    this.update({ pending: { ...operation, status: 'sending' }, error: null });
    await this.deliver(operation);
  }

  async simulateTransaction(): Promise<void> {
    const draft = this.state.confirmation;
    const chatId = this.state.chatId;
    if (!chatId || !canConfirm(draft) || !draft || this.state.pending || this.state.simulating) return;
    const generation = this.generation;
    this.update({ simulating: true, error: null });
    await new Promise(resolve => setTimeout(resolve, 3000));
    if (!this.current(generation, chatId)) return;
    this.update({ simulating: false });
    await this.syncTransactionResult(draft.draftId, draft.version, `DEMO-${crypto.randomUUID()}`);
  }

  returnToChat = () => { if (!this.state.simulating) this.update({ confirmation: null }); };

  openConfirmation = () => {
    const draft = activeDraft(this.state.messages);
    if (this.state.open && !this.state.pending && canConfirm(draft))
      this.update({ confirmation: structuredClone(draft) });
  };

  async retry(): Promise<void> {
    const pending = this.state.pending;
    if (!pending || pending.status === 'sending') return;
    this.update({
      pending: { ...pending, status: 'sending' },
      error: null,
      messages: this.state.messages.map((item) =>
        pending.operation === 'message' && item.messageId === pending.payload.clientMessageId
          ? { ...item, delivery: 'sending' }
          : item,
      ),
    });
    await this.deliver(pending);
  }

  private async deliver(operation: PendingOperation): Promise<void> {
    const chatId = this.state.chatId;
    if (!chatId) return;
    const generation = this.generation;
    try {
      let result: PostResponse;
      if (operation.operation === 'message') result = await this.api.post(chatId, operation.payload);
      else if (operation.operation === 'edit' && this.api.editDraft) result = await this.api.editDraft(chatId, operation.draftId, operation.payload);
      else if (operation.operation === 'result' && this.api.syncTransactionResult) result = await this.api.syncTransactionResult(chatId, operation.draftId, operation.payload);
      else throw new ApiError(400, 'UNSUPPORTED_OPERATION', 'This service does not support draft lifecycle APIs.', false);
      if (!this.current(generation, chatId)) return;
      const messages = mergeMessages(this.state.messages, result.messages);
      const draft = activeDraft(messages);
      const previous = activeDraft(this.state.messages);
      const key = draft ? `${draft.draftId}:${draft.version}` : '';
      const previousKey = previous ? `${previous.draftId}:${previous.version}` : '';
      const handoff =
        operation.operation !== 'result' &&
        canConfirm(draft) &&
        !this.handedOff.has(key) &&
        (key !== previousKey || !canConfirm(previous));
      if (handoff) this.handedOff.add(key);
      const editingTransfer =
        operation.operation === 'edit' &&
        this.state.confirmation &&
        draft &&
        draft.draftId === this.state.confirmation.draftId;
      this.update({
        messages,
        confirmation: operation.operation === 'result'
          ? result.messages.some(item => item.transaction?.draftId === this.state.confirmation?.draftId) ? null : this.state.confirmation
          : handoff || editingTransfer ? structuredClone(draft) : null,
        pending: null,
        error: null,
      });
    } catch (error) {
      if (!this.current(generation, chatId)) return;
      const waiting =
        error instanceof ApiError && error.status === 409 && error.code === CHAT_ERROR_CODE.TURN_IN_PROGRESS;
      const retryable = !(error instanceof ApiError) || error.retryable;
      const status = waiting ? 'waiting' : 'failed';
      this.update({
        messages: this.state.messages.map((item) =>
          operation.operation === 'message' && item.messageId === operation.payload.clientMessageId ? { ...item, delivery: status } : item,
        ),
        pending: retryable ? { ...operation, status, error: errorText(error) } : null,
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
        nextCursor: result.nextCursor,
        hasMore: result.hasMore,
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

