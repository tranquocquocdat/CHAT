import {
  ACTION_TYPE,
  CHAT_BLOCK,
  CHAT_LIMITS,
  CHAT_PHASE,
  DRAFT_STATUS,
  MESSAGE_ROLE,
  MESSAGE_TYPE,
} from './constants';
import { ApiError, type ChatApi } from './chat-state';
import type {
  ActiveDraft,
  Block,
  ChatMessage,
  Draft,
  HistoryPage,
  PostResponse,
  SendPayload,
} from './types';

type ObjectValue = Record<string, unknown>;
const object = (value: unknown): ObjectValue =>
  value && typeof value === 'object' && !Array.isArray(value) ? (value as ObjectValue) : {};
const array = (value: unknown): unknown[] => (Array.isArray(value) ? value : []);
const string = (value: unknown): string => (typeof value === 'string' ? value : '');
const nullableString = (value: unknown): string | null => string(value) || null;
const phase = (value: string) =>
  ({
    NEED_BENEFICIARY: CHAT_PHASE.INFO,
    NEED_INFORMATION: CHAT_PHASE.INFO,
    NEED_SOURCE_ACCOUNT: CHAT_PHASE.INFO,
    NEED_CONFIRMATION: CHAT_PHASE.READY,
  })[value] ||
  value ||
  CHAT_PHASE.CHAT;
const state = (value: unknown): 'missing' | 'filled' | 'verified' | 'warning' | 'error' =>
  value === 'user_entered'
    ? 'filled'
    : ['filled', 'verified', 'warning', 'error'].includes(string(value))
      ? (value as 'filled' | 'verified' | 'warning' | 'error')
      : 'missing';
const marker = (draft: Draft | null): ActiveDraft | null =>
  draft && ([DRAFT_STATUS.INPUT, DRAFT_STATUS.CONFIRM] as readonly string[]).includes(draft.status)
    ? { draft_id: draft.draft_id, version: draft.version }
    : null;
const quickReplyIds = new Set(['qr:transfer_text', 'qr:transfer_image']);

function blocks(raw: unknown): Block[] {
  const result: Block[] = [];
  for (const item of array(raw)) {
    const b = object(item),
      type = string(b.type);
    if (type === CHAT_BLOCK.TEXT || type === 'info_answer')
      result.push({ type: CHAT_BLOCK.TEXT, content: string(b.text) || string(b.fallback_text) });
    else if (type === CHAT_BLOCK.QUICK_REPLIES) {
      const options = array(b.options)
        .map((v) => {
          const o = object(v);
          return {
            id: string(o.id),
            label: string(o.label),
            enabled: quickReplyIds.has(string(o.id)),
          };
        })
        .filter((o) => o.id && o.label);
      if (options.length) result.push({ type: CHAT_BLOCK.QUICK_REPLIES, options });
      else if (string(b.fallback_text))
        result.push({ type: CHAT_BLOCK.TEXT, content: string(b.fallback_text) });
    } else if (type === CHAT_BLOCK.NOTICE)
      result.push({
        type: CHAT_BLOCK.NOTICE,
        content: string(b.text) || string(b.fallback_text),
        code: string(b.code),
        level: ['warning', 'danger'].includes(string(b.level))
          ? (b.level as 'warning' | 'danger')
          : 'info',
      });
    else if (type === 'bank_picker')
      result.push({
        type: CHAT_BLOCK.OPTIONS,
        draft_id: string(b.draft_id),
        version: Number(b.draft_version),
        field: 'bank',
        options: array(b.options).map((v) => {
          const option = object(v);
          return { ref: string(option.option_id), label: string(option.label), detail: '' };
        }),
      });
    else if (type === CHAT_BLOCK.TRANSFER) {
      const fields = object(b.fields),
        bank = object(fields.bank),
        source = object(fields.source_account);
      const field = (name: string) => object(fields[name]);
      const states: NonNullable<Draft['field_states']> = {};
      const sources: Record<string, string> = {};
      for (const [remote, local] of [
        ['bank', 'bank'],
        ['account_no', 'account_no'],
        ['recipient_name', 'beneficiary_name'],
        ['amount', 'amount'],
        ['reference', 'reference'],
      ]) {
        states[local] = state(field(remote).state);
        if (string(field(remote).source)) sources[local] = string(field(remote).source);
      }
      const account = nullableString(field('account_no').value),
        name = nullableString(field('recipient_name').value);
      const amount =
        typeof field('amount').value === 'number' && Number.isSafeInteger(field('amount').value)
          ? (field('amount').value as number)
          : null;
      const missing: string[] = [];
      if (!string(bank.bank_code)) missing.push('bank');
      if (!account) missing.push('account_no');
      if (amount === null || amount <= 0) missing.push('amount');
      if (string(bank.bank_code) && account && !name) missing.push('beneficiary_name');
      if (!string(source.account_no)) missing.push('source_account');
      const risk = string(object(b.risk).level);
      if (risk === 'warning' || risk === 'blocked')
        states.beneficiary_name = risk === 'blocked' ? 'error' : 'warning';
      const ready =
        string(b.status) === DRAFT_STATUS.CONFIRM &&
        missing.length === 0 &&
        risk !== 'warning' &&
        risk !== 'blocked' &&
        !Object.values(states).some((s) => s === 'error' || s === 'warning');
      result.push({
        type: CHAT_BLOCK.TRANSFER,
        draft: {
          draft_id: string(b.draft_id),
          version: Number(b.version),
          status: string(b.status),
          source_account: string(source.account_no)
            ? { ref: string(source.account_no), display: string(source.display) }
            : null,
          target_bank: string(bank.bank_code)
            ? { code: string(bank.bank_code), name: string(bank.name) || string(bank.bank_code) }
            : null,
          target_account: account,
          beneficiary_name: name,
          amount,
          transfer_content: nullableString(field('reference').value),
          missing_fields: missing,
          field_states: states,
          sources,
          review_ready: ready,
          bank_entry: 'input',
          editable: array(b.actions).includes('save'),
        },
      });
      for (const [key, level] of [
        ['warnings', 'warning'],
        ['notices', 'info'],
      ] as const)
        for (const notice of array(b[key])) {
          const n = object(notice);
          result.push({
            type: CHAT_BLOCK.NOTICE,
            code: string(n.code),
            content: string(n.text),
            level,
          });
        }
    } else if (string(b.fallback_text))
      result.push({ type: CHAT_BLOCK.TEXT, content: string(b.fallback_text) });
  }
  return result;
}

function activeDraft(states: unknown, fallback: ActiveDraft | null): ActiveDraft | null {
  const latest = new Map<string, ObjectValue>();
  for (const item of array(states)) {
    const d = object(item),
      id = string(d.draft_id),
      prior = latest.get(id);
    if (id && (!prior || Number(d.version) >= Number(prior.version))) latest.set(id, d);
  }
  if (!latest.size) return fallback;
  const pending = [...latest.values()].filter((d) =>
    ([DRAFT_STATUS.INPUT, DRAFT_STATUS.CONFIRM] as readonly string[]).includes(string(d.status)),
  );
  const current = fallback
    ? pending.find(
        (d) => d.draft_id === fallback.draft_id && Number(d.version) === fallback.version,
      )
    : undefined;
  const selected = current || (pending.length === 1 ? pending[0] : undefined);
  return selected
    ? { draft_id: string(selected.draft_id), version: Number(selected.version) }
    : null;
}

/** Adapts the deployed business API; secrets are added only by the development proxy. */
export function createRemoteApi(basePath = '/remote-chat/sami/v1'): ChatApi {
  const chats = new Map<string, Map<string, ChatMessage>>();
  const echoes = new Map<string, Map<string, string>>();
  const cache = (id: string) => {
    let map = chats.get(id);
    if (!map) {
      map = new Map();
      chats.set(id, map);
    }
    return map;
  };
  async function request(path: string, init: RequestInit = {}): Promise<ObjectValue> {
    const response = await fetch(basePath + path, {
      ...init,
      headers: init.body instanceof FormData ? {} : { 'Content-Type': 'application/json' },
      signal: AbortSignal.timeout(CHAT_LIMITS.REQUEST_TIMEOUT_MS),
    });
    const data: unknown = await response.json().catch(() => ({}));
    if (!response.ok) {
      const root = object(data),
        detail = object(root.detail),
        nested = object(root.error);
      const error = Object.keys(detail).length
        ? detail
        : Object.keys(nested).length
          ? nested
          : root;
      const rawCode = string(error.code);
      const code =
        rawCode === 'SAMI_TURN_IN_PROGRESS' ? 'TURN_IN_PROGRESS' : rawCode || 'HTTP_ERROR';
      const message =
        string(error.message) || string(root.detail) || `API Chat trả lỗi ${response.status}.`;
      throw new ApiError(
        response.status,
        code,
        message,
        code === 'TURN_IN_PROGRESS' || response.status >= 500,
      );
    }
    return object(data);
  }
  function message(chat: string, raw: unknown, client?: string): ChatMessage {
    const m = object(raw),
      mapped = blocks(m.blocks),
      map = cache(chat);
    const id = string(m.message_id);
    if (!id) throw new ApiError(502, 'REMOTE_SCHEMA_ERROR', 'Response thiếu ID tin nhắn.', false);
    const prior = map.get(id);
    const user = m.role === 'user';
    const item: ChatMessage = {
      ...prior,
      message_id: id,
      sequence: prior?.sequence ?? map.size + 1,
      role: user ? MESSAGE_ROLE.USER : MESSAGE_ROLE.SAMI,
      created_at: string(m.created_at),
      ...(user
        ? {
            text: mapped
              .filter((b) => b.type === CHAT_BLOCK.TEXT)
              .map((b) => b.content)
              .join('\n'),
            client_msg_id: client || prior?.client_msg_id,
          }
        : {}),
      blocks: user ? undefined : mapped,
      ...(array(m.blocks).some((v) => object(v).type === 'image')
        ? { attachment: { media_type: 'image/*' } }
        : {}),
    };
    map.set(id, item);
    return item;
  }
  function ordered(chat: string): ChatMessage[] {
    return [...cache(chat).values()].sort(
      (a, b) => Date.parse(a.created_at) - Date.parse(b.created_at) || a.sequence - b.sequence,
    );
  }
  function wire(payload: SendPayload): ObjectValue {
    const base = { client_message_id: payload.client_msg_id, language: payload.language };
    if (payload.type === MESSAGE_TYPE.QUICK_REPLY) {
      if (!payload.quick_reply_id || !quickReplyIds.has(payload.quick_reply_id))
        throw new ApiError(
          400,
          'UNSUPPORTED_QUICK_REPLY',
          'Lựa chọn này chưa được hỗ trợ trong demo.',
          false,
        );
      return {
        ...base,
        type: 'quick_reply',
        quick_reply_id: payload.quick_reply_id,
        ...(payload.text ? { text: payload.text } : {}),
      };
    }
    if (payload.type === MESSAGE_TYPE.ACTION) {
      const action = payload.action;
      if (!action) throw new ApiError(400, 'UNSUPPORTED_ACTION', 'Action không hợp lệ.', false);
      if (action.type === ACTION_TYPE.EDIT) {
        const fields = { ...action.changes } as ObjectValue;
        if ('source_account_ref' in fields) {
          fields.source_account_no = fields.source_account_ref;
          delete fields.source_account_ref;
        }
        return {
          ...base,
          type: 'action',
          action: 'save',
          draft_id: action.draft_id,
          draft_version: action.version,
          fields,
        };
      }
      if ((!action.type || action.type === ACTION_TYPE.SELECT) && 'option_ref' in action)
        return {
          ...base,
          type: 'action',
          action: 'select_option',
          draft_id: action.draft_id,
          draft_version: action.version,
          option_id: action.option_ref,
        };
      throw new ApiError(
        400,
        'UNSUPPORTED_ACTION',
        'Demo chỉ hỗ trợ sửa phiếu và chọn thông tin.',
        false,
      );
    }
    return { ...base, type: CHAT_BLOCK.TEXT, ...(payload.text ? { text: payload.text } : {}) };
  }
  return {
    async create() {
      const data = await request('/chats', {
        method: 'POST',
        body: JSON.stringify({ language: 'vi' }),
      });
      if (data.feature_enabled === false)
        throw new ApiError(503, 'SAMI_UNAVAILABLE', 'Sami đang tạm ngưng phục vụ.', false);
      const chat = string(data.chat_id);
      if (!chat) throw new ApiError(502, 'REMOTE_SCHEMA_ERROR', 'Response thiếu chat_id.', false);
      return {
        chat_id: chat,
        phase: CHAT_PHASE.CHAT,
        messages: data.greeting_message ? [message(chat, data.greeting_message)] : [],
        config: {
          image_enabled: true,
          image_limit_bytes: CHAT_LIMITS.IMAGE_BYTES,
          text_limit: CHAT_LIMITS.TEXT,
        },
      };
    },
    async post(chat, payload): Promise<PostResponse> {
      const value = wire(payload);
      let body: BodyInit = JSON.stringify(value);
      if (payload.type === MESSAGE_TYPE.IMAGE && payload.image) {
        const form = new FormData();
        form.append('message', JSON.stringify(value));
        form.append(
          'image',
          new Blob([Uint8Array.from(atob(payload.image.data_base64), (c) => c.charCodeAt(0))], {
            type: payload.image.media_type,
          }),
          payload.image.media_type === 'image/png' ? 'image.png' : 'image.jpg',
        );
        body = form;
      }
      const data = await request(`/chats/${encodeURIComponent(chat)}/messages`, {
        method: 'POST',
        body,
      });
      const echoId = `action-${payload.client_msg_id}`;
      const echoTime =
        cache(chat).get(echoId)?.created_at ||
        string(object(data.message).created_at) ||
        new Date().toISOString();
      const user = data.user_message
        ? message(chat, data.user_message, payload.client_msg_id)
        : message(
            chat,
            {
              message_id: echoId,
              role: 'user',
              created_at: echoTime,
              blocks: [
                {
                  type: CHAT_BLOCK.TEXT,
                  text:
                    payload.type === MESSAGE_TYPE.ACTION ? 'Cập nhật phiếu' : payload.text || '',
                },
              ],
            },
            payload.client_msg_id,
          );
      const assistant = data.message
        ? message(chat, data.message)
        : message(chat, {
            message_id: `ack-${payload.client_msg_id}`,
            role: 'assistant',
            created_at: new Date().toISOString(),
            blocks: [],
          });
      if (!data.user_message) {
        if (!echoes.has(chat)) echoes.set(chat, new Map());
        echoes.get(chat)!.set(user.message_id, assistant.message_id);
      }
      const slip = assistant.blocks?.find((b) => b.type === CHAT_BLOCK.TRANSFER);
      const draft = slip?.type === CHAT_BLOCK.TRANSFER ? slip.draft : null;
      const active = activeDraft(data.drafts, marker(draft));
      assistant.active_draft = active;
      cache(chat).set(assistant.message_id, assistant);
      const rawDraft = array(object(data.message).blocks)
        .map(object)
        .find((b) => b.type === CHAT_BLOCK.TRANSFER);
      return {
        chat_id: chat,
        turn_id: string(data.turn_id) || `turn-${payload.client_msg_id}`,
        phase: phase(string(rawDraft?.phase)),
        user_message: user,
        assistant_message: assistant,
      };
    },
    async history(chat, before): Promise<HistoryPage> {
      const data = await request(`/chats/${encodeURIComponent(chat)}/messages`);
      const server = array(data.messages).map((m) => message(chat, m));
      // The server list is authoritative, including ties; cached insertion time is not server order.
      const list = [
        ...server,
        ...ordered(chat).filter((m) => !server.some((s) => s.message_id === m.message_id)),
      ];
      for (const [echo, anchor] of echoes.get(chat) || []) {
        const from = list.findIndex((m) => m.message_id === echo);
        if (from < 0 || !list.some((m) => m.message_id === anchor)) continue;
        const [item] = list.splice(from, 1);
        list.splice(
          list.findIndex((m) => m.message_id === anchor),
          0,
          item,
        );
      }
      list.forEach((m, i) => {
        m.sequence = i + 1;
        cache(chat).set(m.message_id, m);
      });
      const lastAssistant = server.filter((m) => m.role === MESSAGE_ROLE.SAMI).at(-1);
      if (lastAssistant) {
        const slip = lastAssistant.blocks?.find((b) => b.type === CHAT_BLOCK.TRANSFER);
        lastAssistant.active_draft = activeDraft(
          data.drafts,
          marker(slip?.type === CHAT_BLOCK.TRANSFER ? slip.draft : null),
        );
      }
      const end = before === null ? list.length : list.findIndex((m) => m.message_id === before);
      if (end < 0) throw new ApiError(400, 'INVALID_CURSOR', 'Cursor lịch sử không hợp lệ.', false);
      const items = list.slice(Math.max(0, end - CHAT_LIMITS.HISTORY_PAGE_SIZE), end);
      const more = end > CHAT_LIMITS.HISTORY_PAGE_SIZE;
      return { items, next_cursor: more ? items[0].message_id : null, has_more: more };
    },
    async close(chat) {
      chats.delete(chat);
      echoes.delete(chat);
    },
  };
}
