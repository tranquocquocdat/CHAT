import { CHAT_LIMITS, MESSAGE_ROLE, MESSAGE_TYPE } from './constants';
import { ApiError, type ChatApi } from './chat-state';
import type { ChatMessage, HistoryPage, PostResponse, SendPayload, TransferDraftData } from './types';

type ObjectValue = Record<string, unknown>;
const object = (value: unknown): ObjectValue =>
  value && typeof value === 'object' && !Array.isArray(value) ? (value as ObjectValue) : {};
const array = (value: unknown): unknown[] => (Array.isArray(value) ? value : []);
const string = (value: unknown): string => (typeof value === 'string' ? value : '');
const nullableString = (value: unknown): string | null => string(value) || null;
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
        const source = object(fields.source_account);
        const account = nullableString(field('account_no').value);
        const name = nullableString(field('recipient_name').value);
        const amount = Number.isSafeInteger(field('amount').value) && Number(field('amount').value) > 0
          ? Number(field('amount').value) : null;
        const missing: string[] = [];
        if (!string(bank.bank_code)) missing.push('bank');
        if (!account) missing.push('account_no');
        if (amount === null) missing.push('amount');
        if (string(bank.bank_code) && account && !name) missing.push('beneficiary_name');
        if (!string(source.account_no)) missing.push('source_account');
        const risk = string(object(block.risk).level);
        const invalid = risk === 'warning' || risk === 'blocked' || Object.values(fields).some((value) =>
          ['error', 'warning'].includes(string(object(value).state)),
        );
        draft = {
          task_type: 'transfer.domestic',
          draft_id: string(block.draft_id),
          version: Number(block.version),
          status: block.status === 'PENDING_CONFIRM' && missing.length === 0 && !invalid
            ? 'PENDING_CONFIRM' : 'PENDING_INPUT',
          source_account: string(source.account_no)
            ? { ref: string(source.account_no), display: string(source.display) } : null,
          target_bank: string(bank.bank_code)
            ? { code: string(bank.bank_code), name: string(bank.name) || string(bank.bank_code) } : null,
          target_account: account,
          beneficiary_name: name,
          amount,
          transfer_content: nullableString(field('reference').value),
          missing_fields: missing,
        };
      }
      for (const notice of [...array(block.warnings), ...array(block.notices)]) {
        const value = string(object(notice).text);
        if (value) text.push(value);
      }
    } else {
      const value = string(block.text) || string(block.fallback_text);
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
    const draft = object(value), id = string(draft.draft_id), prior = latest.get(id);
    if (id && (!prior || Number(draft.version) >= Number(prior.version))) latest.set(id, draft);
  }
  if (!latest.size) return fallback;
  const active = [...latest.values()].filter((draft) => pending(draft.status));
  const selected = active.find((draft) => fallback && draft.draft_id === fallback.draft_id &&
    Number(draft.version) === fallback.version) || (active.length === 1 ? active[0] : undefined);
  if (!selected) return null;
  return snapshots.find((draft) => draft && draft.draft_id === selected.draft_id &&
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
    item.draft?.task_type === 'transfer.domestic' ? item.draft : null,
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
    return object(data);
  }
  function message(
    chat: string, raw: unknown, client?: string, current: TransferDraftData | null = null,
  ): ChatMessage {
    const value = object(raw), mapped = content(value.blocks), map = cache(chat);
    const id = string(value.message_id);
    if (!id) throw new ApiError(502, 'REMOTE_SCHEMA_ERROR', 'Response thiếu ID tin nhắn.', false);
    const prior = map.get(id), user = value.role === 'user';
    const base = {
      message_id: id,
      sequence: prior?.sequence ?? map.size + 1,
      created_at: string(value.created_at),
      text: string(value.text) || mapped.text,
      ...(array(value.blocks).some((block) => object(block).type === 'image')
        ? { attachment: { media_type: 'image/*' } } : {}),
    };
    const item: ChatMessage = user
      ? { ...base, role: MESSAGE_ROLE.USER, client_msg_id: client || prior?.client_msg_id }
      : { ...base, role: MESSAGE_ROLE.SAMI, draft: mapped.draft !== undefined
        ? mapped.draft : prior?.role === MESSAGE_ROLE.SAMI ? prior.draft : current };
    map.set(id, item);
    return item;
  }
  function ordered(chat: string): ChatMessage[] {
    return [...cache(chat).values()].sort((a, b) =>
      Date.parse(a.created_at) - Date.parse(b.created_at) || a.sequence - b.sequence,
    );
  }
  function wire(payload: SendPayload): ObjectValue {
    const base = { client_message_id: payload.client_msg_id, language: payload.language };
    if (payload.type === MESSAGE_TYPE.ACTION) {
      const action = payload.action;
      if (!action || (action.type && action.type !== 'EDIT_DRAFT') ||
        !action.changes || !Object.keys(action.changes).length) {
        throw new ApiError(400, 'UNSUPPORTED_ACTION', 'Demo chỉ hỗ trợ chỉnh sửa phiếu.', false);
      }
      const fields = { ...action.changes } as ObjectValue;
      if ('source_account_ref' in fields) {
        fields.source_account_no = fields.source_account_ref;
        delete fields.source_account_ref;
      }
      return { ...base, type: 'action', action: 'save', draft_id: action.draft_id,
        draft_version: action.version, fields };
    }
    return { ...base, type: 'text', ...(payload.text ? { text: payload.text } : {}) };
  }
  return {
    async create() {
      const data = await request('/chats', { method: 'POST', body: JSON.stringify({ language: 'vi' }) });
      if (data.feature_enabled === false)
        throw new ApiError(503, 'SAMI_UNAVAILABLE', 'Sami đang tạm ngưng phục vụ.', false);
      const chat = string(data.chat_id);
      if (!chat) throw new ApiError(502, 'REMOTE_SCHEMA_ERROR', 'Response thiếu chat_id.', false);
      const messages = data.greeting_message ? [message(chat, data.greeting_message)] : [];
      active.set(chat, null);
      return { chat_id: chat, messages, config: {
        image_enabled: true, image_limit_bytes: CHAT_LIMITS.IMAGE_BYTES, text_limit: CHAT_LIMITS.TEXT,
      } };
    },
    async post(chat, payload): Promise<PostResponse> {
      const value = wire(payload);
      let body: BodyInit = JSON.stringify(value);
      if (payload.type === MESSAGE_TYPE.IMAGE && payload.image) {
        const form = new FormData();
        form.append('message', JSON.stringify(value));
        form.append('image', new Blob([
          Uint8Array.from(atob(payload.image.data_base64), (char) => char.charCodeAt(0)),
        ], { type: payload.image.media_type }), payload.image.media_type === 'image/png' ? 'image.png' : 'image.jpg');
        body = form;
      }
      const data = await request(`/chats/${encodeURIComponent(chat)}/messages`, { method: 'POST', body });
      const echoId = `action-${payload.client_msg_id}`;
      const echoTime = cache(chat).get(echoId)?.created_at || string(object(data.message).created_at) || new Date().toISOString();
      const user = data.user_message
        ? message(chat, data.user_message, payload.client_msg_id)
        : message(chat, { message_id: echoId, role: 'user', created_at: echoTime,
          text: payload.type === MESSAGE_TYPE.ACTION ? 'Cập nhật phiếu' : payload.text || '',
          blocks: payload.image ? [{ type: 'image' }] : [],
        }, payload.client_msg_id);
      const assistant = message(chat, data.message || { message_id: `ack-${payload.client_msg_id}`,
        role: 'assistant', created_at: new Date().toISOString(), blocks: [],
      }, undefined, active.get(chat) || null);
      if (!data.user_message) {
        if (!echoes.has(chat)) echoes.set(chat, new Map());
        echoes.get(chat)!.set(user.message_id, assistant.message_id);
      }
      const fallback = assistant.draft?.task_type === 'transfer.domestic' ? assistant.draft : null;
      assistant.draft = currentDraft(data.drafts, fallback, [fallback, ...snapshots(chat)]);
      active.set(chat, assistant.draft);
      cache(chat).set(assistant.message_id, assistant);
      return { chat_id: chat, messages: [user, assistant] };
    },
    async history(chat, before): Promise<HistoryPage> {
      const data = await request(`/chats/${encodeURIComponent(chat)}/messages`);
      let current: TransferDraftData | null = null;
      const server = array(data.messages).map((raw) => {
        const item = message(chat, raw, undefined, current);
        if (item.role === MESSAGE_ROLE.SAMI)
          current = item.draft?.task_type === 'transfer.domestic' ? item.draft : null;
        return item;
      });
      // The external service supplies full ordered history. Preserve that order even for tied dates.
      const list = [...server, ...ordered(chat).filter((item) =>
        !server.some((saved) => saved.message_id === item.message_id),
      )];
      for (const [echo, anchor] of echoes.get(chat) || []) {
        const index = list.findIndex((item) => item.message_id === echo);
        if (index < 0 || !list.some((item) => item.message_id === anchor)) continue;
        const [item] = list.splice(index, 1);
        list.splice(list.findIndex((saved) => saved.message_id === anchor), 0, item);
      }
      list.forEach((item, index) => {
        item.sequence = index + 1;
        cache(chat).set(item.message_id, item);
      });
      const last = list.filter((item) => item.role === MESSAGE_ROLE.SAMI).at(-1);
      if (last) {
        const fallback = last.draft?.task_type === 'transfer.domestic' ? last.draft : null;
        last.draft = currentDraft(data.drafts, fallback, [fallback, ...snapshots(chat)]);
        active.set(chat, last.draft);
      }
      const end = before === null ? list.length : list.findIndex((item) => item.message_id === before);
      if (end < 0) throw new ApiError(400, 'INVALID_CURSOR', 'Cursor lịch sử không hợp lệ.', false);
      const items = list.slice(Math.max(0, end - CHAT_LIMITS.HISTORY_PAGE_SIZE), end);
      const more = end > CHAT_LIMITS.HISTORY_PAGE_SIZE;
      return { items, next_cursor: more ? items[0].message_id : null, has_more: more };
    },
    async close(chat) {
      chats.delete(chat);
      echoes.delete(chat);
      active.delete(chat);
    },
  };
}
