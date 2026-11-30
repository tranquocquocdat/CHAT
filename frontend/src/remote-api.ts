import { CHAT_LIMITS, MESSAGE_ROLE, MESSAGE_TYPE } from './constants';
import { ApiError, type ChatApi } from './chat-state';
import type { ChatMessage, HistoryPage, PostResponse, SendPayload, TransferDraftData } from './types';

type ObjectValue = Record<string, unknown>;
const object = (value: unknown): ObjectValue =>
  value && typeof value === 'object' && !Array.isArray(value) ? (value as ObjectValue) : {};
const array = (value: unknown): unknown[] => (Array.isArray(value) ? value : []);
const string = (value: unknown): string => (typeof value === 'string' ? value : '');
const nullableString = (value: unknown): string | null => string(value) || null;
// Convert only remote JSON keys; enum/intent values remain unchanged.
function remoteValue(value: unknown): unknown {
  if (Array.isArray(value)) return value.map(remoteValue);
  if (value && typeof value === 'object') return Object.fromEntries(
    Object.entries(value).map(([key, item]) => [key.replace(/_([a-z])/g, (_, letter: string) => letter.toUpperCase()), remoteValue(item)]),
  );
  return value;
}
const pending = (value: unknown) => value === 'PENDING_INPUT' || value === 'PENDING_CONFIRM';

/** External blocks are consumed only at this boundary; the main UI receives text and a snapshot. */
function content(raw: unknown): { text: string; draft?: TransferDraftData | null } {
  const text: string[] = [];
  let draft: TransferDraftData | null | undefined;
  for (const item of array(raw)) {
    const block = object(item);
    if (block.type === 'transfer_draft') {
      if (!pending(block.status)) {
        draft = null;
      } else {
        const fields = object(block.fields);
        const field = (name: string) => object(fields[name]);
        const bank = object(fields.bank);
        const source = object(fields.sourceAccount);
        const account = nullableString(field('accountNo').value);
        const name = nullableString(field('recipientName').value);
        const amount = Number.isSafeInteger(field('amount').value) && Number(field('amount').value) > 0
          ? Number(field('amount').value) : null;
        const missing: string[] = [];
        if (!string(bank.bankCode)) missing.push('bank');
        if (!account) missing.push('accountNo');
        if (amount === null) missing.push('amount');
        if (string(bank.bankCode) && account && !name) missing.push('beneficiaryName');
        if (!string(source.accountNo)) missing.push('sourceAccount');
        const risk = string(object(block.risk).level);
        const invalid = risk === 'warning' || risk === 'blocked' || Object.values(fields).some((value) =>
          ['error', 'warning'].includes(string(object(value).state)),
        );
        draft = {
          taskType: 'transfer.domestic',
          draftId: string(block.draftId),
          version: Number(block.version),
          status: block.status === 'PENDING_CONFIRM' && missing.length === 0 && !invalid
            ? 'PENDING_CONFIRM' : 'PENDING_INPUT',
          sourceAccount: string(source.accountNo)
            ? { ref: string(source.accountNo), display: string(source.display) } : null,
          targetBank: string(bank.bankCode)
            ? { code: string(bank.bankCode), name: string(bank.name) || string(bank.bankCode) } : null,
          targetAccount: account,
          beneficiaryName: name,
          amount,
          transferContent: nullableString(field('reference').value),
          missingFields: missing,
        };
      }
      for (const notice of [...array(block.warnings), ...array(block.notices)]) {
        const value = string(object(notice).text);
        if (value) text.push(value);
      }
    } else {
      const value = string(block.text) || string(block.fallbackText);
      if (value) text.push(value);
    }
  }
  return { text: text.join('\n'), ...(draft !== undefined ? { draft } : {}) };
}

function currentDraft(
  states: unknown,
  fallback: TransferDraftData | null,
  snapshots: (TransferDraftData | null | undefined)[],
): TransferDraftData | null {
  const latest = new Map<string, ObjectValue>();
  for (const value of array(states)) {
    const draft = object(value), id = string(draft.draftId), prior = latest.get(id);
    if (id && (!prior || Number(draft.version) >= Number(prior.version))) latest.set(id, draft);
  }
  if (!latest.size) return fallback;
  const active = [...latest.values()].filter((draft) => pending(draft.status));
  const selected = active.find((draft) => fallback && draft.draftId === fallback.draftId &&
    Number(draft.version) === fallback.version) || (active.length === 1 ? active[0] : undefined);
  if (!selected) return null;
  return snapshots.find((draft) => draft && draft.draftId === selected.draftId &&
    draft.version === Number(selected.version)) || null;
}

/** Adapts the deployed business API; secrets are supplied only by the development proxy. */
export function createRemoteApi(basePath = '/remote-chat/sami/v1'): ChatApi {
  const chats = new Map<string, Map<string, ChatMessage>>();
  const echoes = new Map<string, Map<string, string>>();
  const active = new Map<string, TransferDraftData | null>();
  const cache = (chat: string) => {
    let map = chats.get(chat);
    if (!map) {
      map = new Map();
      chats.set(chat, map);
    }
    return map;
  };
  const snapshots = (chat: string) => [...cache(chat).values()].map((item) =>
    item.draft?.taskType === 'transfer.domestic' ? item.draft : null,
  );
  async function request(path: string, init: RequestInit = {}): Promise<ObjectValue> {
    const response = await fetch(basePath + path, {
      ...init,
      headers: init.body instanceof FormData ? {} : { 'Content-Type': 'application/json' },
      signal: AbortSignal.timeout(CHAT_LIMITS.REQUEST_TIMEOUT_MS),
    });
    const data: unknown = await response.json().catch(() => ({}));
    if (!response.ok) {
      const root = object(data), detail = object(root.detail), nested = object(root.error);
      const error = Object.keys(detail).length ? detail : Object.keys(nested).length ? nested : root;
      const rawCode = string(error.code);
      const code = rawCode === 'SAMI_TURN_IN_PROGRESS' ? 'TURN_IN_PROGRESS' : rawCode || 'HTTP_ERROR';
      throw new ApiError(response.status, code,
        string(error.message) || string(root.detail) || `API Chat trả lỗi ${response.status}.`,
        code === 'TURN_IN_PROGRESS' || response.status >= 500,
      );
    }
    return object(remoteValue(data));
  }
  function message(
    chat: string, raw: unknown, client?: string, current: TransferDraftData | null = null,
  ): ChatMessage {
    const value = object(raw), mapped = content(value.blocks), map = cache(chat);
    const id = string(value.messageId);
    if (!id) throw new ApiError(502, 'REMOTE_SCHEMA_ERROR', 'Response thiếu ID tin nhắn.', false);
    const prior = map.get(id), user = value.role === 'user';
    const base = {
      messageId: id,
      sequence: prior?.sequence ?? map.size + 1,
      createdAt: string(value.createdAt),
      text: string(value.text) || mapped.text,
      ...(array(value.blocks).some((block) => object(block).type === 'image')
        ? { attachment: { mediaType: 'image/*' } } : {}),
    };
    const item: ChatMessage = user
      ? { ...base, role: MESSAGE_ROLE.USER, clientMessageId: client || prior?.clientMessageId }
      : { ...base, role: MESSAGE_ROLE.SAMI, draft: mapped.draft !== undefined
        ? mapped.draft : prior?.role === MESSAGE_ROLE.SAMI ? prior.draft : current };
    map.set(id, item);
    return item;
  }
  function ordered(chat: string): ChatMessage[] {
    return [...cache(chat).values()].sort((a, b) =>
      Date.parse(a.createdAt) - Date.parse(b.createdAt) || a.sequence - b.sequence,
    );
  }
  function wire(payload: SendPayload): ObjectValue {
    const base = { client_message_id: payload.clientMessageId, language: payload.language || 'vi' };
    if (payload.type === MESSAGE_TYPE.ACTION) {
      const action = payload.action;
      if (!action || (action.type && action.type !== 'EDIT_DRAFT') ||
        !action.changes || !Object.keys(action.changes).length) {
        throw new ApiError(400, 'UNSUPPORTED_ACTION', 'Demo chỉ hỗ trợ chỉnh sửa phiếu.', false);
      }
      const fields: ObjectValue = {
        ...(action.changes.amount !== undefined ? {amount: action.changes.amount} : {}),
        ...(action.changes.bankCode !== undefined ? {bank_code: action.changes.bankCode} : {}),
        ...(action.changes.accountNo !== undefined ? {account_no: action.changes.accountNo} : {}),
        ...(action.changes.reference !== undefined ? {reference: action.changes.reference} : {}),
        ...(action.changes.sourceAccountRef !== undefined ? {source_account_no: action.changes.sourceAccountRef} : {}),
      };
      return { ...base, type: 'action', action: 'save', draft_id: action.draftId,
        draft_version: action.version, fields };
    }
    return { ...base, type: 'text', ...(payload.text ? { text: payload.text } : {}) };
  }
  return {
    async create() {
      const data = await request('/chats', { method: 'POST', body: JSON.stringify({ language: 'vi' }) });
      if (data.featureEnabled === false)
        throw new ApiError(503, 'SAMI_UNAVAILABLE', 'Sami đang tạm ngưng phục vụ.', false);
      const chat = string(data.chatId);
      if (!chat) throw new ApiError(502, 'REMOTE_SCHEMA_ERROR', 'Response thiếu chatId.', false);
      const messages = data.greetingMessage ? [message(chat, data.greetingMessage)] : [];
      active.set(chat, null);
      return { chatId: chat, messages, config: {
        imageEnabled: true, imageLimitBytes: CHAT_LIMITS.IMAGE_BYTES, textLimit: CHAT_LIMITS.TEXT,
      } };
    },
    async post(chat, payload): Promise<PostResponse> {
      const value = wire(payload);
      let body: BodyInit = JSON.stringify(value);
      if (payload.type === MESSAGE_TYPE.IMAGE && payload.image) {
        const form = new FormData();
        form.append('message', JSON.stringify(value));
        form.append('image', new Blob([
          Uint8Array.from(atob(payload.image.dataBase64), (char) => char.charCodeAt(0)),
        ], { type: payload.image.mediaType }), payload.image.mediaType === 'image/png' ? 'image.png' : 'image.jpg');
        body = form;
      }
      const data = await request(`/chats/${encodeURIComponent(chat)}/messages`, { method: 'POST', body });
      const echoId = `action-${payload.clientMessageId}`;
      const echoTime = cache(chat).get(echoId)?.createdAt || string(object(data.message).createdAt) || new Date().toISOString();
      const user = data.userMessage
        ? message(chat, data.userMessage, payload.clientMessageId)
        : message(chat, { messageId: echoId, role: 'user', createdAt: echoTime,
          text: payload.type === MESSAGE_TYPE.ACTION ? 'Cập nhật phiếu' : payload.text || '',
          blocks: payload.image ? [{ type: 'image' }] : [],
        }, payload.clientMessageId);
      const assistant = message(chat, data.message || { messageId: `ack-${payload.clientMessageId}`,
        role: 'assistant', createdAt: new Date().toISOString(), blocks: [],
      }, undefined, active.get(chat) || null);
      if (!data.userMessage) {
        if (!echoes.has(chat)) echoes.set(chat, new Map());
        echoes.get(chat)!.set(user.messageId, assistant.messageId);
      }
      const fallback = assistant.draft?.taskType === 'transfer.domestic' ? assistant.draft : null;
      assistant.draft = currentDraft(data.drafts, fallback, [fallback, ...snapshots(chat)]);
      active.set(chat, assistant.draft);
      cache(chat).set(assistant.messageId, assistant);
      return { chatId: chat, messages: [user, assistant] };
    },
    async history(chat, before): Promise<HistoryPage> {
      const data = await request(`/chats/${encodeURIComponent(chat)}/messages`);
      let current: TransferDraftData | null = null;
      const server = array(data.messages).map((raw) => {
        const item = message(chat, raw, undefined, current);
        if (item.role === MESSAGE_ROLE.SAMI)
          current = item.draft?.taskType === 'transfer.domestic' ? item.draft : null;
        return item;
      });
      // The external service supplies full ordered history. Preserve that order even for tied dates.
      const list = [...server, ...ordered(chat).filter((item) =>
        !server.some((saved) => saved.messageId === item.messageId),
      )];
      for (const [echo, anchor] of echoes.get(chat) || []) {
        const index = list.findIndex((item) => item.messageId === echo);
        if (index < 0 || !list.some((item) => item.messageId === anchor)) continue;
        const [item] = list.splice(index, 1);
        list.splice(list.findIndex((saved) => saved.messageId === anchor), 0, item);
      }
      list.forEach((item, index) => {
        item.sequence = index + 1;
        cache(chat).set(item.messageId, item);
      });
      const last = list.filter((item) => item.role === MESSAGE_ROLE.SAMI).at(-1);
      if (last) {
        const fallback = last.draft?.taskType === 'transfer.domestic' ? last.draft : null;
        last.draft = currentDraft(data.drafts, fallback, [fallback, ...snapshots(chat)]);
        active.set(chat, last.draft);
      }
      const end = before === null ? list.length : list.findIndex((item) => item.messageId === before);
      if (end < 0) throw new ApiError(400, 'INVALID_CURSOR', 'Cursor lịch sử không hợp lệ.', false);
      const items = list.slice(Math.max(0, end - CHAT_LIMITS.HISTORY_PAGE_SIZE), end);
      const more = end > CHAT_LIMITS.HISTORY_PAGE_SIZE;
      return { items, nextCursor: more ? items[0].messageId : null, hasMore: more };
    },
    async close(chat) {
      chats.delete(chat);
      echoes.delete(chat);
      active.delete(chat);
    },
  };
}

