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
  id: string, sequence: number, role: 'USER' | 'SAMI' = 'SAMI', clientId?: string,
): ChatMessage => {
  const base = { messageId: id, sequence, createdAt: '2026-11-15T08:00:00Z' };
  return role === 'USER'
    ? { ...base, role, clientMessageId: clientId, text: '500k', draft: null }
    : { ...base, role, text: `Tin ${sequence}`, draft: null };
};
const response = (payload: SendPayload): PostResponse => ({
  chatId: 'chat-1',
  messages: [message('user-2', 2, 'USER', payload.clientMessageId), message('sami-3', 3)],
});
function apiWith(overrides: Partial<ChatApi> = {}): ChatApi {
  return {
    create: async () => ({
      chatId: 'chat-1',
      messages: [message('greeting', 1)],
    }),
    post: async (_chat, payload) => response(payload),
    history: async () => ({ items: [message('greeting', 1)], nextCursor: null, hasMore: false }),
    close: async () => undefined,
    ...overrides,
  };
}

describe('ChatController session and delivery behavior', () => {
  it('retries text with the same ID and content without duplicating the optimistic message', async () => {
    const sent: SendPayload[] = [];
    const controller = new ChatController(
      apiWith({
        post: async (_chat, payload) => {
          sent.push(payload);
          if (sent.length === 1) throw new Error('lost response');
          const result = response(payload);
          result.messages[0].text = payload.text;
          return result;
        },
      }),
    );
    await controller.open();
    await controller.send({
      type: 'TEXT',
      text: 'Chuyển tiền bằng tin nhắn',
    });
    expect(controller.getSnapshot().pending?.payload).toMatchObject({
      type: 'TEXT',
      text: 'Chuyển tiền bằng tin nhắn',
    });
    await controller.retry();
    expect(sent[1]).toBe(sent[0]);
    expect(sent[0].clientMessageId).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(sent[1].clientMessageId).toBe(sent[0].clientMessageId);
    expect(controller.getSnapshot().messages.filter((m) => m.role === 'USER')).toHaveLength(1);
    expect(controller.getSnapshot().pending).toBeNull();
  });


  it('keeps the exact typed edit for retry and applies the current draft snapshot', async () => {
    const sent: SendPayload[] = [];
    const controller = new ChatController(
      apiWith({
        post: async (_id, payload) => {
          sent.push(payload);
          if (sent.length === 1) throw new Error('response lost');
          const completed = response(payload);
          return completed;
        },
      }),
    );
    await controller.open();
    const changes = { amount: 700000, reference: 'Tien cho' };
    await controller.send({
      type: 'ACTION',
      action: { type: 'EDIT_DRAFT', draftId: 'd1', version: 2, changes },
    });
    changes.amount = 1;
    expect(controller.getSnapshot().messages.at(-1)?.text).toBe('Cập nhật phiếu');
    const action = controller.getSnapshot().pending?.payload.action;
    expect(action?.type).toBe('EDIT_DRAFT');
    if (action?.type === 'EDIT_DRAFT') expect(Object.isFrozen(action.changes)).toBe(true);
    await controller.retry();
    expect(sent[1]).toBe(sent[0]);
    expect(sent[1].action).toEqual({
      type: 'EDIT_DRAFT',
      draftId: 'd1',
      version: 2,
      changes: { amount: 700000, reference: 'Tien cho' },
    });
    expect(sent[1]).not.toHaveProperty('text');
    expect(controller.getSnapshot().messages.at(-1)?.draft).toBeNull();
  });

  it('rejects overlong composer text and disabled images without adding a turn', async () => {
    const controller = new ChatController(
      apiWith({
        create: async () => ({
          chatId: 'chat-1',
          messages: [],
          config: { imageEnabled: false, imageLimitBytes: 2097152, textLimit: 500 },
        }),
      }),
    );
    await controller.open();
    await controller.send({ type: 'TEXT', text: 'a'.repeat(501) });
    expect(controller.getSnapshot().messages).toHaveLength(0);
    expect(controller.getSnapshot().pending).toBeNull();
    await controller.send({
      type: 'IMAGE',
      image: { mediaType: 'image/png', dataBase64: 'fixture' },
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
          items: [message('user-2', 2, 'USER', sent[0].clientMessageId), message('sami-3', 3)],
          nextCursor: 'before-2',
          hasMore: true,
        }),
      }),
    );
    await controller.open();
    const image = { mediaType: 'image/png' as const, dataBase64: 'original-image' };
    await controller.send(
      { type: 'IMAGE', text: '500k', image },
      'data:image/png;base64,original-image',
    );
    image.dataBase64 = 'changed-after-send';
    expect(controller.getSnapshot().pending?.status).toBe('failed');
    expect(controller.getSnapshot().messages).toHaveLength(2);
    const retrying = controller.retry();
    expect(controller.getSnapshot().messages.at(-1)?.delivery).toBe('sending');
    await retrying;
    expect(sent[1]).toBe(sent[0]);
    expect(sent[1].image?.dataBase64).toBe('original-image');
    expect(controller.getSnapshot().messages.map((item) => item.messageId)).toEqual([
      'greeting',
      'user-2',
      'sami-3',
    ]);
    expect(controller.getSnapshot().messages[1].localImage).toContain('original-image');
    await controller.loadHistory();
    expect(controller.getSnapshot().messages.map((item) => item.messageId)).toEqual([
      'greeting',
      'user-2',
      'sami-3',
    ]);
    expect(controller.getSnapshot().messages[1].localImage).toContain('original-image');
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
    expect(sent[1].clientMessageId).toBe(sent[0].clientMessageId);
    expect(controller.getSnapshot().pending).toBeNull();
    expect(controller.getSnapshot().messages.filter((item) => item.role === 'USER')).toHaveLength(
      1,
    );
  });

  it('ignores a late create result and closes its abandoned server session', async () => {
    const first = deferred<{ chatId: string; messages: ChatMessage[] }>();
    const closed: string[] = [];
    let creates = 0;
    const controller = new ChatController(
      apiWith({
        create: async () =>
          ++creates === 1 ? first.promise : { chatId: 'chat-2', messages: [] },
        close: async (id) => {
          closed.push(id);
        },
      }),
    );
    const opening = controller.open();
    await controller.close();
    await controller.open();
    first.resolve({ chatId: 'abandoned-chat', messages: [message('old', 1)] });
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
    history.resolve({ items: [message('late-history', 9)], nextCursor: 'old', hasMore: true });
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
          messages: [message('user-5', 5, 'USER', payload.clientMessageId), message('sami-6', 6)],
        }),
        history: async (_id, cursor) => {
          cursors.push(cursor);
          return cursor === null
            ? {
                items: [message('sami-3', 3), message('sami-4', 4)],
                nextCursor: 'cursor-3',
                hasMore: true,
              }
            : {
                items: [message('greeting', 1), message('user-2', 2, 'USER', 'historic-client')],
                nextCursor: null,
                hasMore: false,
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


});

