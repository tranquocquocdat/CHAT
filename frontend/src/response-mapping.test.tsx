import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { ChatPanel } from './ChatPanel';
import { ChatController } from './chat-state';
import type { Draft, ChatMessage } from './types';
import { activeDraft, supplementInput } from './response-model';

const draft: Draft = {
  taskType: 'transfer.domestic', draftId: 'd1', version: 2, status: 'PENDING_CONFIRM',
  sourceAccount: { ref: 'source-demo', display: 'SacomPay •• 6789' },
  targetBank: { code: '970436', name: 'Vietcombank' }, targetAccount: '0123456789',
  beneficiaryName: 'NGUYEN THI LAN', amount: 500000, transferContent: 'Tien cho', missingFields: [],
};
const sami = (id: string, sequence: number, current: Draft | null): ChatMessage => ({
  messageId: id, role: 'SAMI', createdAt: new Date(Date.UTC(2026, 10, 26) + sequence).toISOString(), text: 'Bạn kiểm tra phiếu nhé.', draft: current,
});

describe('compact message presentation', () => {
  it.each([
    ['ready', draft],
    ['incomplete', { ...draft, status: 'PENDING_INPUT' as const, amount: null, missingFields: ['amount'] }],
    ['awaiting validation', { ...draft, status: 'PENDING_INPUT' as const }],
  ])('keeps %s transfer messages conversational without exposing a draft or form', async (_, snapshot) => {
    const controller = new ChatController({
      create: async () => ({ chatId: 'c1', messages: [sami('s1', 1, snapshot)] }),
      post: async () => { throw new Error('unused'); },
      history: async () => ({ items: [], nextCursor: null, hasMore: false }), close: async () => {}, editDraft: async () => { throw Error('unused'); }, syncTransactionResult: async () => { throw Error('unused'); },
    });
    await controller.open();
    const html = renderToStaticMarkup(<ChatPanel controller={controller} state={controller.getSnapshot()} />);
    expect(html).toContain('Bạn kiểm tra phiếu nhé.');
    expect(html).not.toContain('Phiếu chuyển tiền');
    expect(html).not.toContain('NGUYEN THI LAN');
    expect(html).not.toContain('supplement-form');
    expect(html).not.toContain('form bên dưới');
    if (snapshot.missingFields.length) expect(html).not.toContain('Sami cần thêm thông tin:');
    expect(controller.getSnapshot().confirmation).toBeNull();
  });

  it('preserves leading zeros and version in edits and sends only changed fields', () => {
    expect(supplementInput(draft, { bankCode: '970418', accountNo: '0011223344', amount: '600000', reference: 'Tien cho', sourceAccountRef: 'reserve' })).toEqual({
      draftId: 'd1', version: 2, changes: { bankCode: '970418', accountNo: '0011223344', amount: 600000, sourceAccountRef: 'reserve' },
    });
    expect(supplementInput(draft, { amount: '500000', reference: 'Tien cho' })).toBeNull();
    for (const amount of ['0', '1.5', '9007199254740992']) expect(supplementInput(draft, { amount })).toBeNull();
    expect(supplementInput(draft, { accountNo: '012ab!' })).toBeNull();
    expect(supplementInput(draft, { sourceAccountRef: '' })).toBeNull();
    expect(supplementInput(draft, { reference: 'x'.repeat(191) })).toBeNull();
  });

  it('allows valid virtual-account prefixes while rejecting malformed identifiers', () => {
    expect(supplementInput(draft, { accountNo: 'V0888309634187' })?.changes).toEqual({ accountNo: 'V0888309634187' });
    for (const accountNo of ['notanaccount', '12', 'ABC/123', 'A'.repeat(35) + '1']) expect(supplementInput(draft, { accountNo })).toBeNull();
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
      create: async () => ({ chatId: 'c1', messages: [sami('latest', 3, null)] }),
      post: async () => { throw new Error('unused'); },
      history: async () => ({ items: [sami('old', 1, draft)], nextCursor: null, hasMore: false }), close: async () => {}, editDraft: async () => { throw Error('unused'); }, syncTransactionResult: async () => { throw Error('unused'); },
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

