import { afterEach, describe, expect, it, vi } from 'vitest';
import { createRemoteApi } from './remote-api';
import type { SendPayload } from './types';

function remoteJson(value: unknown): string {
 const raw = (v: unknown): unknown => Array.isArray(v) ? v.map(raw) : v && typeof v === 'object'
  ? Object.fromEntries(Object.entries(v).map(([k, x]) => [k.replace(/[A-Z]/g, letter => '_' + letter.toLowerCase()), raw(x)])) : v;
 return JSON.stringify(raw(value));
}
const draft = {
  type: 'transfer_draft', draftId: 'drf-test', version: 3, status: 'PENDING_INPUT',
  fields: {
    bank: { bankCode: null, name: null, state: 'missing' },
    accountNo: { value: null, state: 'missing' },
    recipientName: { value: null, state: 'missing' },
    amount: { value: 6000, source: 'text', state: 'filled' },
    reference: { value: 'demo transfer', source: 'default', state: 'filled' },
    sourceAccount: { accountNo: '0000000001', display: 'Demo ****0001' },
  },
  risk: { level: 'none' }, warnings: [],
  notices: [{ code: 'TB-05', text: 'Cần ngân hàng và số tài khoản.' }],
};
const message = (
  id: string, role = 'assistant', blocks: unknown[] = [draft],
  time = '2026-11-16T16:43:28+07:00',
) => ({ messageId: id, role, createdAt: time, blocks });
const reply = {
  user_message: message('user-1', 'user', [{ type: 'text', text: '6000d' }], '2026-11-16T16:43:26+07:00'),
  message: message('sami-1'),
  drafts: [{ draftId: 'drf-test', version: 3, status: 'PENDING_INPUT' }],
};
const payload: SendPayload = {
  clientMessageId: 'client-1', type: 'TEXT', text: '6000d', language: 'vi',
};
afterEach(() => vi.unstubAllGlobals());
function server(data: unknown) {
  const fetcher = vi.fn(async (_input: RequestInfo | URL, _init?: RequestInit) =>
    new Response(remoteJson(data), { status: 200, headers: { 'Content-Type': 'application/json' } }),
  );
  vi.stubGlobal('fetch', fetcher);
  return fetcher;
}

describe('deployed Chat Service adapter', () => {
  it('normalizes external blocks into plain text and a compact draft snapshot', async () => {
    const fetcher = server(reply);
    const result = await createRemoteApi().post('cht-test', payload);
    expect(fetcher.mock.calls[0][0]).toBe('/remote-chat/sami/v1/chats/cht-test/messages');
    const init = fetcher.mock.calls[0][1] as RequestInit;
    expect(JSON.parse(init.body as string)).toEqual({
      client_message_id: 'client-1', type: 'text', text: '6000d', language: 'vi',
    });
    expect(init.headers).not.toHaveProperty('Authorization');
    expect(Object.keys(result).sort()).toEqual(['chatId', 'messages']);
    expect(result.messages[0]).toMatchObject({
      messageId: 'user-1', role: 'USER', text: '6000d', clientMessageId: 'client-1',
    });
    const sami = result.messages[1];
    expect(sami).toMatchObject({ role: 'SAMI', text: 'Cần ngân hàng và số tài khoản.' });
    expect(sami).not.toHaveProperty('blocks');
    expect(sami).not.toHaveProperty('active_draft');
    expect(sami.draft).toEqual({
      taskType: 'transfer.domestic', draftId: 'drf-test', version: 3, status: 'PENDING_INPUT',
      amount: 6000, targetBank: null, targetAccount: null, beneficiaryName: null,
      sourceAccount: { ref: '0000000001', display: 'Demo ****0001' },
      transferContent: 'demo transfer', missingFields: ['bank', 'accountNo'],
    });
  });

  it('opens with plain greeting text and closes locally without sending DELETE', async () => {
    const fetcher = server({
      chatId: 'cht-test', feature_enabled: true,
      greeting_message: message('greeting', 'assistant', [
        { type: 'text', text: 'Xin chào' },
        { type: 'quick_replies', options: [{ id: 'qr:handoff', label: 'Gặp nhân viên' }] },
      ]),
    });
    const api = createRemoteApi();
    const result = await api.create();
    expect(Object.keys(result).sort()).toEqual(['chatId', 'config', 'messages']);
    expect(result.messages[0]).toMatchObject({ text: 'Xin chào', draft: null });
    await api.close('cht-test');
    expect(fetcher).toHaveBeenCalledTimes(1);
  });

  it('maps only versioned form edits and preserves their exact retry body', async () => {
    const fetcher = server(reply);
    const api = createRemoteApi();
    const edit: SendPayload = {
      clientMessageId: 'edit-1', language: 'vi', type: 'ACTION',
      action: { draftId: 'drf-test', version: 3, changes: { amount: 7000, sourceAccountRef: '0002' } },
    };
    await api.post('cht-test', edit);
    await api.post('cht-test', edit);
    const init = fetcher.mock.calls[0][1] as RequestInit;
    expect(JSON.parse(init.body as string)).toEqual({
      client_message_id: 'edit-1', type: 'action', action: 'save', draft_id: 'drf-test',
      draft_version: 3, fields: { amount: 7000, source_account_no: '0002' }, language: 'vi',
    });
    expect((fetcher.mock.calls[1][1] as RequestInit).body).toBe(init.body);
    await expect(api.post('cht-test', {
      ...payload, type: 'ACTION', action: { type: 'SELECT_OPTION', option_ref: 'old-option' } as never,
    })).rejects.toMatchObject({ code: 'UNSUPPORTED_ACTION' });
  });

  it('uploads images using the external multipart envelope', async () => {
    const fetcher = server(reply);
    await createRemoteApi().post('cht-test', {
      ...payload, type: 'IMAGE', image: { mediaType: 'image/png', dataBase64: 'AA==' },
    });
    const init = fetcher.mock.calls[0][1] as RequestInit;
    expect(init.body).toBeInstanceOf(FormData);
    const form = init.body as FormData;
    expect(JSON.parse(form.get('message') as string)).toMatchObject({
      client_message_id: 'client-1', type: 'text', text: '6000d',
    });
    expect(form.get('image')).toBeInstanceOf(Blob);
    expect(init.headers).not.toHaveProperty('Content-Type');
  });

  it('merges history and POST IDs while retaining client association and cursor pages', async () => {
    const fetcher = server(reply);
    const api = createRemoteApi();
    const sent = await api.post('cht-test', payload);
    fetcher.mockImplementation(async () => new Response(remoteJson({
      messages: [message('greeting', 'assistant', [{ type: 'text', text: 'hello' }],
        '2026-11-16T16:00:00+07:00'), reply.user_message, reply.message], drafts: reply.drafts,
    }), { status: 200 }));
    const page = await api.history('cht-test', null);
    expect(page.items.map((i) => i.messageId)).toEqual(['user-1', 'sami-1']);
    expect(page.items[0].clientMessageId).toBe('client-1');
    expect(page.items[1].messageId).toBe(sent.messages[1].messageId);
    expect(page.hasMore).toBe(true);
    const older = await api.history('cht-test', page.nextCursor);
    expect(older.items.map((i) => i.messageId)).toEqual(['greeting']);
    expect(older.nextCursor).toBeNull();
  });

  it('carries the current snapshot onto an unrelated reply then clears it on closure', async () => {
    const fetcher = server(reply);
    const api = createRemoteApi();
    await api.post('cht-test', payload);
    fetcher.mockImplementation(async () => new Response(remoteJson({
      ...reply, message: message('unrelated', 'assistant', [{ type: 'text', text: 'Xin chào' }]),
    }), { status: 200 }));
    const unrelated = await api.post('cht-test', { ...payload, clientMessageId: 'hello' });
    expect(unrelated.messages[1].draft).toMatchObject({ draftId: 'drf-test', version: 3 });
    fetcher.mockImplementation(async () => new Response(remoteJson({
      ...reply, drafts: [{ draftId: 'drf-test', version: 4, status: 'CANCELLED' }],
      message: message('cancel', 'assistant', [{ type: 'text', text: 'Đã hủy' }]),
    }), { status: 200 }));
    expect((await api.post('cht-test', { ...payload, clientMessageId: 'cancel' })).messages[1].draft).toBeNull();
  });

  it('reports nested remote in-progress conflicts with shared retry semantics', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(remoteJson({
      detail: { code: 'SAMI_TURN_IN_PROGRESS', message: 'Đang xử lý' },
    }), { status: 409 })));
    await expect(createRemoteApi().post('cht-test', payload)).rejects.toMatchObject({
      code: 'TURN_IN_PROGRESS', retryable: true, status: 409,
    });
  });

  it('keeps closure after older history is mapped again without draft metadata', async () => {
    const fetcher = server(reply);
    const api = createRemoteApi();
    await api.post('cht-test', payload);
    const closed = message('closed', 'assistant', [{ type: 'text', text: 'Đã hủy' }]);
    fetcher.mockImplementation(async () => new Response(remoteJson({
      message: closed, drafts: [{ draftId: 'drf-test', version: 4, status: 'CANCELLED' }],
    }), { status: 200 }));
    await api.post('cht-test', { ...payload, clientMessageId: 'cancel' });
    fetcher.mockImplementation(async () => new Response(remoteJson({
      messages: [reply.user_message, reply.message, closed], drafts: [],
    }), { status: 200 }));
    const page = await api.history('cht-test', null);
    expect(page.items.find((item) => item.messageId === 'closed')?.draft).toBeNull();
  });

  it('keeps a synthetic user form edit before its server reply in history', async () => {
    const raw = { ...reply, user_message: null };
    const fetcher = server(raw);
    const api = createRemoteApi();
    const sent = await api.post('cht-test', {
      clientMessageId: 'edit-1', language: 'vi', type: 'ACTION',
      action: { type: 'EDIT_DRAFT', draftId: 'drf-test', version: 2, changes: { amount: 6000 } },
    });
    fetcher.mockImplementation(async () => new Response(remoteJson({
      messages: [raw.message], drafts: reply.drafts,
    }), { status: 200 }));
    const page = await api.history('cht-test', null);
    expect(page.items.map((i) => i.role)).toEqual(['USER', 'SAMI']);
    expect(page.items[0].messageId).toBe(sent.messages[0].messageId);
  });

  it('uses server order when timestamps tie and older messages arrive after POST', async () => {
    const stamp = '2026-11-16T16:43:28+07:00';
    const sameTime = { ...reply, user_message: { ...reply.user_message, createdAt: stamp } };
    const fetcher = server(sameTime);
    const api = createRemoteApi();
    await api.post('cht-test', payload);
    fetcher.mockImplementation(async () => new Response(remoteJson({
      messages: [message('old-user', 'user', [{ type: 'text', text: 'older' }], stamp),
        message('old-sami', 'assistant', [{ type: 'text', text: 'older reply' }], stamp),
        sameTime.user_message, sameTime.message], drafts: reply.drafts,
    }), { status: 200 }));
    const newest = await api.history('cht-test', null);
    expect(newest.items.map((m) => m.messageId)).toEqual(['user-1', 'sami-1']);
    const oldest = await api.history('cht-test', newest.nextCursor);
    expect(oldest.items.map((m) => m.messageId)).toEqual(['old-user', 'old-sami']);
  });

  it('resolves state by draft ID and latest version without depending on array order', async () => {
    server({ ...reply, drafts: [...reply.drafts, { draftId: 'old-draft', version: 9, status: 'CANCELLED' }] });
    const result = await createRemoteApi().post('cht-test', payload);
    expect(result.messages[1].draft).toMatchObject({ draftId: 'drf-test', version: 3 });
  });

  it('never reactivates a terminal snapshot or marks blocked fields ready', async () => {
    const fetcher = server({ ...reply, drafts: [], message: message('finished', 'assistant', [
      { ...draft, status: 'COMPLETED' },
    ]) });
    const api = createRemoteApi();
    expect((await api.post('cht-test', payload)).messages[1].draft).toBeNull();
    fetcher.mockImplementation(async () => new Response(remoteJson({
      ...reply, message: message('warned', 'assistant', [{ ...draft, status: 'PENDING_CONFIRM', risk: { level: 'blocked' } }]),
    }), { status: 200 }));
    expect((await api.post('cht-test', payload)).messages[1].draft?.status).toBe('PENDING_INPUT');
  });
});

