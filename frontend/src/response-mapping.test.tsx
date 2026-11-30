import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { ChatPanel } from './ChatPanel';
import { ChatController } from './chat-state';
import type { Draft, ChatMessage } from './types';
import { activeDraft, supplementInput } from './response-model';

const draft: Draft = {
  task_type: 'transfer.domestic', draft_id: 'd1', version: 2, status: 'PENDING_CONFIRM',
  source_account: { ref: 'source-demo', display: 'SacomPay •• 6789' },
  target_bank: { code: '970436', name: 'Vietcombank' }, target_account: '0123456789',
  beneficiary_name: 'NGUYEN THI LAN', amount: 500000, transfer_content: 'Tien cho', missing_fields: [],
};
const sami = (id: string, sequence: number, current: Draft | null): ChatMessage => ({
  message_id: id, sequence, role: 'SAMI', created_at: '2026-11-26T00:00:00Z', text: 'Bạn kiểm tra phiếu nhé.', draft: current,
});

describe('compact message presentation', () => {
  it.each([
    ['ready', draft],
    ['incomplete', { ...draft, status: 'PENDING_INPUT' as const, amount: null, missing_fields: ['amount'] }],
    ['awaiting validation', { ...draft, status: 'PENDING_INPUT' as const }],
  ])('keeps %s transfer messages conversational without exposing a draft or form', async (_, snapshot) => {
    const controller = new ChatController({
      create: async () => ({ chat_id: 'c1', messages: [sami('s1', 1, snapshot)] }),
      post: async () => { throw new Error('unused'); },
      history: async () => ({ items: [], next_cursor: null, has_more: false }), close: async () => {},
    });
    await controller.open();
    const html = renderToStaticMarkup(<ChatPanel controller={controller} state={controller.getSnapshot()} />);
    expect(html).toContain('Bạn kiểm tra phiếu nhé.');
    expect(html).not.toContain('Phiếu chuyển tiền');
    expect(html).not.toContain('NGUYEN THI LAN');
    expect(html).not.toContain('supplement-form');
    expect(html).not.toContain('form bên dưới');
    if (snapshot.missing_fields.length) expect(html).toContain('Số tiền cần chuyển');
    expect(controller.getSnapshot().confirmation).toBeNull();
  });

  it('preserves leading zeros and version in edits and sends only changed fields', () => {
    expect(supplementInput(draft, { bank_code: '970418', account_no: '0011223344', amount: '600000', reference: 'Tien cho', source_account_ref: 'reserve' })).toEqual({
      type: 'ACTION', action: { type: 'EDIT_DRAFT', draft_id: 'd1', version: 2, changes: { bank_code: '970418', account_no: '0011223344', amount: 600000, source_account_ref: 'reserve' } },
    });
    expect(supplementInput(draft, { amount: '500000', reference: 'Tien cho' })).toBeNull();
    for (const amount of ['0', '1.5', '9007199254740992']) expect(supplementInput(draft, { amount })).toBeNull();
    expect(supplementInput(draft, { account_no: '012ab!' })).toBeNull();
    expect(supplementInput(draft, { source_account_ref: '' })).toBeNull();
    expect(supplementInput(draft, { reference: 'x'.repeat(191) })).toBeNull();
  });

  it('allows valid virtual-account prefixes while rejecting malformed identifiers', () => {
    expect(supplementInput(draft, { account_no: 'V0888309634187' })?.action?.changes).toEqual({ account_no: 'V0888309634187' });
    for (const account_no of ['notanaccount', '12', 'ABC/123', 'A'.repeat(35) + '1']) expect(supplementInput(draft, { account_no })).toBeNull();
  });

  it('uses the latest Sami draft including null even when older history is prepended', () => {
    const old = sami('old', 1, draft);
    const closed = sami('closed', 4, null);
    expect(activeDraft([closed, old])).toBeNull();
    const next = { ...draft, version: 3 };
    expect(activeDraft([sami('new', 5, next), old, closed])).toEqual(next);
  });

  it('keeps historical transfer snapshots as text when an old ready draft is loaded', async () => {
    const controller = new ChatController({
      create: async () => ({ chat_id: 'c1', messages: [sami('latest', 3, null)] }),
      post: async () => { throw new Error('unused'); },
      history: async () => ({ items: [sami('old', 1, draft)], next_cursor: null, has_more: false }), close: async () => {},
    });
    await controller.open();
    await controller.loadHistory();
    const html = renderToStaticMarkup(<ChatPanel controller={controller} state={controller.getSnapshot()} />);
    expect(controller.getSnapshot().messages).toHaveLength(2);
    expect(html).not.toContain('Phiếu chuyển tiền');
    expect(html).not.toContain('supplement-form');
    expect(controller.getSnapshot().confirmation).toBeNull();
  });
});
