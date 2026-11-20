import { afterEach, describe, expect, it, vi } from 'vitest';
import { createRemoteApi } from './remote-api';
import type { SendPayload } from './types';

const draft = {
  type: 'transfer_draft',
  draft_id: 'drf-test',
  version: 3,
  status: 'PENDING_INPUT',
  phase: 'NEED_BENEFICIARY',
  fields: {
    bank: { bank_code: null, name: null, state: 'missing' },
    account_no: { value: null, state: 'missing' },
    recipient_name: { value: null, state: 'missing' },
    amount: { value: 6000, source: 'text', state: 'filled' },
    reference: { value: 'demo transfer', source: 'default', state: 'filled' },
    source_account: { account_no: '0000000001', display: 'Demo ****0001' },
  },
  risk: { level: 'none' },
  warnings: [],
  notices: [{ code: 'TB-05', text: 'Cần ngân hàng và số tài khoản.' }],
  actions: ['save'],
};
const message = (
  id: string,
  role = 'assistant',
  blocks: unknown[] = [draft],
  time = '2026-11-16T16:43:28+07:00',
) => ({ message_id: id, role, created_at: time, blocks });
const reply = {
  turn_id: 'trn-test',
  user_message: message(
    'user-1',
    'user',
    [{ type: 'text', text: '6000d' }],
    '2026-11-16T16:43:26+07:00',
  ),
  message: message('sami-1'),
  drafts: [{ draft_id: 'drf-test', version: 3, status: 'PENDING_INPUT' }],
};
const payload: SendPayload = {
  client_msg_id: 'client-1',
  type: 'TEXT',
  text: '6000d',
  language: 'vi',
};
afterEach(() => vi.unstubAllGlobals());
function server(data: unknown) {
  const fetcher = vi.fn(
    async (_input: RequestInfo | URL, _init?: RequestInit) =>
      new Response(JSON.stringify(data), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
  );
  vi.stubGlobal('fetch', fetcher);
  return fetcher;
}

describe('deployed Chat Service adapter', () => {
  it('sends a native quick_reply and preserves its client ID for replay', async () => {
    const fetcher = server({
      ...reply,
      drafts: [],
      message: message('quick-reply', 'assistant', [
        { type: 'text', text: 'Quý khách vui lòng nhập ngân hàng, số tài khoản, số tiền.' },
      ]),
    });
    const api = createRemoteApi();
    const quick = {
      ...payload,
      type: 'QUICK_REPLY' as const,
      quick_reply_id: 'qr:transfer_text',
      text: 'Chuyển tiền bằng tin nhắn',
    };
    await api.post('cht-test', quick);
    await api.post('cht-test', quick);
    const first = JSON.parse((fetcher.mock.calls[0][1] as RequestInit).body as string);
    expect(first).toEqual({
      client_message_id: 'client-1',
      type: 'quick_reply',
      quick_reply_id: 'qr:transfer_text',
      text: 'Chuyển tiền bằng tin nhắn',
      language: 'vi',
    });
    expect((fetcher.mock.calls[1][1] as RequestInit).body).toBe(
      (fetcher.mock.calls[0][1] as RequestInit).body,
    );
  });
  it('maps greeting quick replies into buttons and leaves handoff outside the demo', async () => {
    server({
      chat_id: 'cht-test',
      feature_enabled: true,
      greeting_message: message('greeting', 'assistant', [
        {
          type: 'quick_replies',
          options: [
            { id: 'qr:transfer_text', label: 'Chuyển tiền bằng tin nhắn' },
            { id: 'qr:transfer_image', label: 'Chuyển tiền bằng ảnh' },
            { id: 'qr:handoff', label: 'Gặp nhân viên' },
          ],
        },
      ]),
    });
    const result = await createRemoteApi().create();
    expect(result.messages[0].blocks).toContainEqual({
      type: 'quick_replies',
      options: [
        { id: 'qr:transfer_text', label: 'Chuyển tiền bằng tin nhắn', enabled: true },
        { id: 'qr:transfer_image', label: 'Chuyển tiền bằng ảnh', enabled: true },
        { id: 'qr:handoff', label: 'Gặp nhân viên', enabled: false },
      ],
    });
  });
  it('sends the exact lowercase text contract and normalizes the supplied response shape', async () => {
    const fetcher = server(reply);
    const api = createRemoteApi();
    const result = await api.post('cht-test', payload);
    expect(fetcher.mock.calls[0][0]).toBe('/remote-chat/sami/v1/chats/cht-test/messages');
    const init = fetcher.mock.calls[0][1] as RequestInit;
    expect(JSON.parse(init.body as string)).toEqual({
      client_message_id: 'client-1',
      type: 'text',
      text: '6000d',
      language: 'vi',
    });
    expect(init.headers).not.toHaveProperty('Authorization');
    expect(result.user_message.client_msg_id).toBe('client-1');
    expect(result.user_message.role).toBe('USER');
    expect(result.user_message.text).toBe('6000d');
    expect(result.assistant_message.role).toBe('SAMI');
    expect(result).not.toHaveProperty('blocks');
    expect(result).not.toHaveProperty('active_draft');
    expect(result).not.toHaveProperty('draft_status');
    expect(result.phase).toBe('NEED_INFO');
    expect(result.assistant_message.blocks!).toContainEqual(
      expect.objectContaining({
        type: 'notice',
        code: 'TB-05',
        content: 'Cần ngân hàng và số tài khoản.',
      }),
    );
    const slip = result.assistant_message.blocks!.find((b) => b.type === 'transfer_draft');
    expect(slip?.type === 'transfer_draft' && slip.draft).toMatchObject({
      amount: 6000,
      target_bank: null,
      target_account: null,
      review_ready: false,
      missing_fields: ['bank', 'account_no'],
      bank_entry: 'input',
    });
    expect(result.assistant_message.active_draft).toEqual({ draft_id: 'drf-test', version: 3 });
  });
  it('opens with the deployed greeting envelope and closes locally without a nonexistent DELETE', async () => {
    const fetcher = server({
      chat_id: 'cht-test',
      feature_enabled: true,
      resumed: false,
      greeting_message: message('greeting', 'assistant', [{ type: 'text', text: 'Xin chào' }]),
    });
    const api = createRemoteApi();
    const result = await api.create();
    expect(result.messages[0].blocks).toContainEqual({ type: 'text', content: 'Xin chào' });
    await api.close('cht-test');
    expect(fetcher).toHaveBeenCalledTimes(1);
  });
  it('maps local draft edit and selection to verified lowercase remote actions', async () => {
    const fetcher = server(reply);
    const api = createRemoteApi();
    await api.post('cht-test', {
      ...payload,
      type: 'ACTION',
      text: undefined,
      action: {
        type: 'EDIT_DRAFT',
        draft_id: 'drf-test',
        version: 3,
        changes: { amount: 7000, bank_code: 'VCB' },
      },
    });
    expect(JSON.parse((fetcher.mock.calls[0][1] as RequestInit).body as string)).toEqual({
      client_message_id: 'client-1',
      type: 'action',
      action: 'save',
      draft_id: 'drf-test',
      draft_version: 3,
      fields: { amount: 7000, bank_code: 'VCB' },
      language: 'vi',
    });
    await api.post('cht-test', {
      ...payload,
      type: 'ACTION',
      text: undefined,
      action: { draft_id: 'drf-test', version: 3, option_ref: 'bank-option' },
    });
    expect(JSON.parse((fetcher.mock.calls[1][1] as RequestInit).body as string)).toMatchObject({
      action: 'select_option',
      option_id: 'bank-option',
    });
  });
  it('uploads the image in the deployed multipart envelope', async () => {
    const fetcher = server(reply);
    await createRemoteApi().post('cht-test', {
      ...payload,
      type: 'IMAGE',
      image: { media_type: 'image/png', data_base64: 'AA==' },
    });
    const init = fetcher.mock.calls[0][1] as RequestInit;
    expect(init.body).toBeInstanceOf(FormData);
    const form = init.body as FormData;
    expect(JSON.parse(form.get('message') as string)).toMatchObject({
      client_message_id: 'client-1',
      type: 'text',
      text: '6000d',
    });
    expect(form.get('image')).toBeInstanceOf(Blob);
    expect(init.headers).not.toHaveProperty('Content-Type');
  });
  it('merges history and POST server IDs without losing the client association and pages locally', async () => {
    const fetcher = server(reply);
    const api = createRemoteApi();
    const sent = await api.post('cht-test', payload);
    fetcher.mockResolvedValue(
      new Response(
        JSON.stringify({
          messages: [
            message(
              'greeting',
              'assistant',
              [{ type: 'text', text: 'hello' }],
              '2026-11-16T16:00:00+07:00',
            ),
            reply.user_message,
            reply.message,
          ],
          drafts: reply.drafts,
        }),
        { status: 200 },
      ),
    );
    const page = await api.history('cht-test', null);
    expect(page.items.map((i) => i.message_id)).toEqual(['user-1', 'sami-1']);
    expect(page.items[0].client_msg_id).toBe('client-1');
    expect(page.items[1].message_id).toBe(sent.assistant_message.message_id);
    expect(page.has_more).toBe(true);
    const older = await api.history('cht-test', page.next_cursor);
    expect(older.items.map((i) => i.message_id)).toEqual(['greeting']);
    expect(older.next_cursor).toBeNull();
  });
  it('clears active state after a terminal server draft and rejects unsupported action shapes', async () => {
    server({
      ...reply,
      drafts: [{ draft_id: 'drf-test', version: 4, status: 'CANCELLED' }],
      message: message('cancel', 'assistant', [{ type: 'text', text: 'Đã hủy' }]),
    });
    const api = createRemoteApi();
    const result = await api.post('cht-test', payload);
    expect(result.assistant_message.active_draft).toBeNull();
    await expect(
      api.post('cht-test', {
        ...payload,
        type: 'ACTION',
        action: { type: 'CONFIRM_DRAFT' } as never,
      }),
    ).rejects.toMatchObject({ code: 'UNSUPPORTED_ACTION' });
  });
  it('reports nested remote errors and maps in-progress conflicts to controller semantics', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () =>
          new Response(
            JSON.stringify({ detail: { code: 'SAMI_TURN_IN_PROGRESS', message: 'Đang xử lý' } }),
            { status: 409 },
          ),
      ),
    );
    await expect(createRemoteApi().post('cht-test', payload)).rejects.toMatchObject({
      code: 'TURN_IN_PROGRESS',
      retryable: true,
      status: 409,
    });
  });
  it('keeps a locally echoed action before its server reply when history has no user action message', async () => {
    const raw = { ...reply, user_message: null };
    const fetcher = server(raw);
    const api = createRemoteApi();
    const action: SendPayload = {
      ...payload,
      type: 'ACTION',
      text: undefined,
      action: { type: 'EDIT_DRAFT', draft_id: 'drf-test', version: 2, changes: { amount: 6000 } },
    };
    const result = await api.post('cht-test', action);
    fetcher.mockResolvedValue(
      new Response(JSON.stringify({ messages: [raw.message], drafts: reply.drafts }), {
        status: 200,
      }),
    );
    const page = await api.history('cht-test', null);
    expect(page.items.map((i) => i.role)).toEqual(['USER', 'SAMI']);
    expect(page.items[0].message_id).toBe(result.user_message.message_id);
  });
  it('uses server order for equal timestamps even when older messages were fetched after POST', async () => {
    const stamp = '2026-11-16T16:43:28+07:00';
    const oldUser = message('old-user', 'user', [{ type: 'text', text: 'older' }], stamp),
      oldAssistant = message(
        'old-sami',
        'assistant',
        [{ type: 'text', text: 'older reply' }],
        stamp,
      );
    const sameTime = { ...reply, user_message: { ...reply.user_message, created_at: stamp } };
    const fetcher = server(sameTime);
    const api = createRemoteApi();
    await api.post('cht-test', payload);
    const data = {
      messages: [oldUser, oldAssistant, sameTime.user_message, sameTime.message],
      drafts: reply.drafts,
    };
    fetcher.mockImplementation(async () => new Response(JSON.stringify(data), { status: 200 }));
    const newest = await api.history('cht-test', null);
    expect(newest.items.map((m) => m.message_id)).toEqual(['user-1', 'sami-1']);
    const oldest = await api.history('cht-test', newest.next_cursor);
    expect(oldest.items.map((m) => m.message_id)).toEqual(['old-user', 'old-sami']);
  });
  it('resolves the current draft by ID/latest version without assuming drafts array order', async () => {
    server({
      ...reply,
      drafts: [...reply.drafts, { draft_id: 'old-draft', version: 9, status: 'CANCELLED' }],
    });
    const result = await createRemoteApi().post('cht-test', payload);
    expect(result.assistant_message.active_draft).toEqual({ draft_id: 'drf-test', version: 3 });
  });
  it('does not reactivate a terminal transfer block when the states array is empty', async () => {
    server({
      ...reply,
      drafts: [],
      message: message('finished', 'assistant', [{ ...draft, status: 'COMPLETED' }]),
    });
    expect(
      (await createRemoteApi().post('cht-test', payload)).assistant_message.active_draft,
    ).toBeNull();
  });
});
