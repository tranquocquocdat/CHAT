import { describe, expect, it } from 'vitest';
import { ApiError, ChatController, type ChatApi } from './chat-state';
import type { ChatMessage, HistoryPage, PostResponse, SendPayload } from './types';

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}
const message = (
  id: string,
  sequence: number,
  role: 'USER' | 'SAMI' = 'SAMI',
  clientId?: string,
): ChatMessage => ({
  message_id: id,
  sequence,
  role,
  created_at: '2026-11-15T08:00:00Z',
  client_msg_id: clientId,
  ...(role === 'SAMI'
    ? { blocks: [{ type: 'text', content: `Tin ${sequence}` }] }
    : { text: '500k' }),
});
const response = (payload: SendPayload): PostResponse => ({
  chat_id: 'chat-1',
  turn_id: 'turn-1',
  phase: 'ENOUGH_INFO',
  user_message: message('user-2', 2, 'USER', payload.client_msg_id),
  assistant_message: message('sami-3', 3),
});
function apiWith(overrides: Partial<ChatApi> = {}): ChatApi {
  return {
    create: async () => ({
      chat_id: 'chat-1',
      phase: 'NEED_INFO',
      messages: [message('greeting', 1)],
    }),
    post: async (_chat, payload) => response(payload),
    history: async () => ({ items: [message('greeting', 1)], next_cursor: null, has_more: false }),
    close: async () => undefined,
    ...overrides,
  };
}

describe('ChatController session and delivery behavior', () => {
  it('retries a quick reply with the same ID and label without duplicating the optimistic message', async () => {
    const sent: SendPayload[] = [];
    const controller = new ChatController(
      apiWith({
        post: async (_chat, payload) => {
          sent.push(payload);
          if (sent.length === 1) throw new Error('lost response');
          const result = response(payload);
          result.user_message.text = payload.text;
          return result;
        },
      }),
    );
    await controller.open();
    await controller.send({
      type: 'QUICK_REPLY',
      quick_reply_id: 'qr:transfer_text',
      text: 'Chuyển tiền bằng tin nhắn',
    });
    expect(controller.getSnapshot().pending?.payload).toMatchObject({
      type: 'QUICK_REPLY',
      quick_reply_id: 'qr:transfer_text',
      text: 'Chuyển tiền bằng tin nhắn',
    });
    await controller.retry();
    expect(sent[1]).toBe(sent[0]);
    expect(sent[1].client_msg_id).toBe(sent[0].client_msg_id);
    expect(controller.getSnapshot().messages.filter((m) => m.role === 'USER')).toHaveLength(1);
    expect(controller.getSnapshot().pending).toBeNull();
  });
  it('applies a POST image-disabled flag without changing limits, retry payload or text availability', async () => {
    const sent: SendPayload[] = [];
    const controller = new ChatController(
      apiWith({
        create: async () => ({
          chat_id: 'chat-1',
          phase: 'CHAT',
          messages: [],
          config: { image_enabled: true, image_limit_bytes: 123456, text_limit: 400 },
        }),
        post: async (_id, payload) => {
          sent.push(payload);
          if (sent.length === 1) throw new Error('response lost');
          return sent.length === 2
            ? { ...response(payload), image_enabled: false }
            : response(payload);
        },
      }),
    );
    await controller.open();
    await controller.send({
      type: 'IMAGE',
      text: 'QR',
      image: { media_type: 'image/png', data_base64: 'original-image' },
    });
    const originalPayload = structuredClone(sent[0]);
    await controller.retry();
    expect(controller.getSnapshot().config).toEqual({
      image_enabled: false,
      image_limit_bytes: 123456,
      text_limit: 400,
    });
    expect(sent[1]).toBe(sent[0]);
    expect(sent[1]).toEqual(originalPayload);
    const idsBefore = controller.getSnapshot().messages.map((item) => item.message_id);
    await controller.send({
      type: 'IMAGE',
      image: { media_type: 'image/png', data_base64: 'another-image' },
    });
    expect(controller.getSnapshot().messages.map((item) => item.message_id)).toEqual(idsBefore);
    await controller.send({ type: 'TEXT', text: '500k' });
    expect(sent.map((item) => item.type)).toEqual(['IMAGE', 'IMAGE', 'TEXT']);
    expect(controller.getSnapshot().pending).toBeNull();
    expect(controller.getSnapshot().error).toBeNull();
    expect(controller.getSnapshot().config.image_enabled).toBe(false);
  });

  it('ignores a late POST image flag after switching to a new session', async () => {
    const late = deferred<PostResponse>();
    let creates = 0;
    let sent!: SendPayload;
    const controller = new ChatController(
      apiWith({
        create: async () => ({
          chat_id: `chat-${++creates}`,
          phase: 'CHAT',
          messages: [],
          config: { image_enabled: true, image_limit_bytes: 654321, text_limit: 350 },
        }),
        post: async (_id, payload) => {
          sent = payload;
          return late.promise;
        },
      }),
    );
    await controller.open();
    const sending = controller.send({
      type: 'IMAGE',
      image: { media_type: 'image/png', data_base64: 'fixture' },
    });
    await controller.close();
    await controller.open();
    late.resolve({ ...response(sent), image_enabled: false });
    await sending;
    expect(controller.getSnapshot().chatId).toBe('chat-2');
    expect(controller.getSnapshot().config).toEqual({
      image_enabled: true,
      image_limit_bytes: 654321,
      text_limit: 350,
    });
    expect(controller.getSnapshot().messages).toEqual([]);
  });

  it('keeps the exact typed edit for retry and applies the response marker when stored message is legacy', async () => {
    const sent: SendPayload[] = [];
    const controller = new ChatController(
      apiWith({
        post: async (_id, payload) => {
          sent.push(payload);
          if (sent.length === 1) throw new Error('response lost');
          const completed = response(payload);
          return {
            ...completed,
            phase: 'CHAT',
            assistant_message: { ...completed.assistant_message, active_draft: null },
          };
        },
      }),
    );
    await controller.open();
    const changes = { amount: 700000, reference: 'Tien cho' };
    await controller.send({
      type: 'ACTION',
      action: { type: 'EDIT_DRAFT', draft_id: 'd1', version: 2, changes },
    });
    changes.amount = 1;
    expect(controller.getSnapshot().messages.at(-1)?.text).toBe('Cập nhật phiếu chuyển tiền');
    const action = controller.getSnapshot().pending?.payload.action;
    expect(action?.type).toBe('EDIT_DRAFT');
    if (action?.type === 'EDIT_DRAFT') expect(Object.isFrozen(action.changes)).toBe(true);
    await controller.retry();
    expect(sent[1]).toBe(sent[0]);
    expect(sent[1].action).toEqual({
      type: 'EDIT_DRAFT',
      draft_id: 'd1',
      version: 2,
      changes: { amount: 700000, reference: 'Tien cho' },
    });
    expect(sent[1]).not.toHaveProperty('text');
    expect(controller.getSnapshot().messages.at(-1)?.active_draft).toBeNull();
    expect(controller.getSnapshot().phase).toBe('CHAT');
  });

  it('rejects overlong composer text and disabled images without adding a turn', async () => {
    const controller = new ChatController(
      apiWith({
        create: async () => ({
          chat_id: 'chat-1',
          phase: 'CHAT',
          messages: [],
          config: { image_enabled: false, image_limit_bytes: 2097152, text_limit: 500 },
        }),
      }),
    );
    await controller.open();
    await controller.send({ type: 'TEXT', text: 'a'.repeat(501) });
    expect(controller.getSnapshot().messages).toHaveLength(0);
    expect(controller.getSnapshot().pending).toBeNull();
    await controller.send({
      type: 'IMAGE',
      image: { media_type: 'image/png', data_base64: 'fixture' },
    });
    expect(controller.getSnapshot().messages).toHaveLength(0);
    await controller.send({ type: 'TEXT', text: 'a'.repeat(500) });
    expect(controller.getSnapshot().messages.filter((item) => item.role === 'USER')).toHaveLength(
      1,
    );
  });
  it('retries the exact image payload and reconciles one optimistic message with overlapping history', async () => {
    const sent: SendPayload[] = [];
    const controller = new ChatController(
      apiWith({
        post: async (_chat, payload) => {
          sent.push(payload);
          if (sent.length === 1) throw new Error('response lost');
          return response(payload);
        },
        history: async () => ({
          items: [message('user-2', 2, 'USER', sent[0].client_msg_id), message('sami-3', 3)],
          next_cursor: 'before-2',
          has_more: true,
        }),
      }),
    );
    await controller.open();
    const image = { media_type: 'image/png' as const, data_base64: 'original-image' };
    await controller.send(
      { type: 'IMAGE', text: '500k', image },
      'data:image/png;base64,original-image',
    );
    image.data_base64 = 'changed-after-send';
    expect(controller.getSnapshot().pending?.status).toBe('failed');
    expect(controller.getSnapshot().messages).toHaveLength(2);
    const retrying = controller.retry();
    expect(controller.getSnapshot().messages.at(-1)?.delivery).toBe('sending');
    await retrying;
    expect(sent[1]).toBe(sent[0]);
    expect(sent[1].image?.data_base64).toBe('original-image');
    expect(controller.getSnapshot().messages.map((item) => item.message_id)).toEqual([
      'greeting',
      'user-2',
      'sami-3',
    ]);
    expect(controller.getSnapshot().messages[1].local_image).toContain('original-image');
    await controller.loadHistory();
    expect(controller.getSnapshot().messages.map((item) => item.message_id)).toEqual([
      'greeting',
      'user-2',
      'sami-3',
    ]);
    expect(controller.getSnapshot().messages[1].local_image).toContain('original-image');
  });

  it('keeps a 409 turn waiting and refuses a different turn until the same payload is retried', async () => {
    const sent: SendPayload[] = [];
    const controller = new ChatController(
      apiWith({
        post: async (_chat, payload) => {
          sent.push(payload);
          if (sent.length === 1) throw new ApiError(409, 'TURN_IN_PROGRESS', 'Đang xử lý', true);
          return response(payload);
        },
      }),
    );
    await controller.open();
    await controller.send({ type: 'TEXT', text: '500k' });
    expect(controller.getSnapshot().pending?.status).toBe('waiting');
    await controller.send({ type: 'TEXT', text: '900k' });
    expect(sent).toHaveLength(1);
    await controller.retry();
    expect(sent[1].client_msg_id).toBe(sent[0].client_msg_id);
    expect(controller.getSnapshot().pending).toBeNull();
    expect(controller.getSnapshot().messages.filter((item) => item.role === 'USER')).toHaveLength(
      1,
    );
  });

  it('ignores a late create result and closes its abandoned server session', async () => {
    const first = deferred<{ chat_id: string; phase: string; messages: ChatMessage[] }>();
    const closed: string[] = [];
    let creates = 0;
    const controller = new ChatController(
      apiWith({
        create: async () =>
          ++creates === 1 ? first.promise : { chat_id: 'chat-2', phase: 'NEED_INFO', messages: [] },
        close: async (id) => {
          closed.push(id);
        },
      }),
    );
    const opening = controller.open();
    await controller.close();
    await controller.open();
    first.resolve({ chat_id: 'abandoned-chat', phase: 'NEED_INFO', messages: [message('old', 1)] });
    await opening;
    expect(controller.getSnapshot().chatId).toBe('chat-2');
    expect(controller.getSnapshot().messages).toEqual([]);
    expect(closed).toEqual(['abandoned-chat']);
  });

  it('never restores a closed session from a late send or history response', async () => {
    const post = deferred<PostResponse>();
    const history = deferred<HistoryPage>();
    let captured!: SendPayload;
    const controller = new ChatController(
      apiWith({
        post: async (_id, payload) => {
          captured = payload;
          return post.promise;
        },
        history: async () => history.promise,
      }),
    );
    await controller.open();
    const sending = controller.send({ type: 'TEXT', text: '500k' });
    const loading = controller.loadHistory();
    await controller.close();
    post.resolve(response(captured));
    history.resolve({ items: [message('late-history', 9)], next_cursor: 'old', has_more: true });
    await Promise.all([sending, loading]);
    expect(controller.getSnapshot().open).toBe(false);
    expect(controller.getSnapshot().messages).toEqual([]);
    expect(controller.getSnapshot().pending).toBeNull();
  });

  it('prepends cursor pages by sequence with equal timestamps and interleaved new messages', async () => {
    const cursors: (string | null)[] = [];
    const controller = new ChatController(
      apiWith({
        post: async (_id, payload) => ({
          ...response(payload),
          user_message: message('user-5', 5, 'USER', payload.client_msg_id),
          assistant_message: message('sami-6', 6),
        }),
        history: async (_id, cursor) => {
          cursors.push(cursor);
          return cursor === null
            ? {
                items: [message('sami-3', 3), message('sami-4', 4)],
                next_cursor: 'cursor-3',
                has_more: true,
              }
            : {
                items: [message('greeting', 1), message('user-2', 2, 'USER', 'historic-client')],
                next_cursor: null,
                has_more: false,
              };
        },
      }),
    );
    await controller.open();
    await controller.loadHistory();
    await controller.send({ type: 'TEXT', text: '500k' });
    await controller.loadHistory();
    expect(cursors).toEqual([null, 'cursor-3']);
    expect(controller.getSnapshot().messages.map((item) => item.sequence)).toEqual([
      1, 2, 3, 4, 5, 6,
    ]);
    expect(controller.getSnapshot().hasMore).toBe(false);
  });

  it('sends selected option references with the displayed draft version and discards late actions', async () => {
    const actionResponse = deferred<PostResponse>();
    let sent!: SendPayload;
    const controller = new ChatController(
      apiWith({
        post: async (_id, payload) => {
          sent = payload;
          return actionResponse.promise;
        },
      }),
    );
    await controller.open();
    const sending = controller.send({
      type: 'ACTION',
      text: 'Chọn mẹ (Vietcombank)',
      action: { draft_id: 'draft-1', version: 4, option_ref: 'option-A' },
    });
    expect(sent.action).toEqual({ draft_id: 'draft-1', version: 4, option_ref: 'option-A' });
    expect(sent).not.toHaveProperty('text');
    expect(controller.getSnapshot().messages.at(-1)?.text).toBe('Chọn mẹ (Vietcombank)');
    await controller.close();
    actionResponse.resolve(response(sent));
    await sending;
    expect(controller.getSnapshot().messages).toEqual([]);
  });
});
