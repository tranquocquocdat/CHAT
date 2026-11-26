import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { ChatPanel, TransferSlip } from './ChatPanel';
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
  it('renders assistant text and its typed draft directly without blocks', async () => {
    const controller = new ChatController({
      create: async () => ({ chat_id: 'c1', messages: [sami('s1', 1, draft)] }),
      post: async () => { throw new Error('unused'); },
      history: async () => ({ items: [], next_cursor: null, has_more: false }), close: async () => {},
    });
    await controller.open();
    const html = renderToStaticMarkup(<ChatPanel controller={controller} state={controller.getSnapshot()} />);
    expect(html).toContain('Bạn kiểm tra phiếu nhé.');
    expect(html).toContain('Phiếu chuyển tiền');
    expect(html).toContain('NGUYEN THI LAN');
    expect(html).not.toContain('Gợi ý số tiền');
  });

  it('always exposes the supplement form, including a draft missing only amount', () => {
    const html = renderToStaticMarkup(<TransferSlip draft={{ ...draft, status: 'PENDING_INPUT', amount: null, missing_fields: ['amount'] }} onSupplement={() => {}} />);
    expect(html).toContain('Chưa có số tiền');
    expect(html).toContain('supplement-form');
    expect(html).toContain('Gửi thông tin bổ sung');
  });

  it('uses the separately loaded bank and account catalogs in the edit form', () => {
    const html = renderToStaticMarkup(<TransferSlip draft={draft} banks={[{ code: '970407', name: 'Techcombank from catalog' }]} accounts={[{ ref: 'reserve', display: 'Tai khoan du phong', balance: 1000000 }]} onSupplement={() => {}} />);
    expect(html).toContain('<option value="970407">Techcombank from catalog</option>');
    expect(html).toContain('Tai khoan du phong');
    expect(html).toContain('Chỉnh sửa thông tin');
    expect(html).toContain('maxLength="190"');
  });

  it('keeps a complete but invalid draft pending until server validation succeeds', () => {
    const html = renderToStaticMarkup(<TransferSlip draft={{ ...draft, status: 'PENDING_INPUT' }} />);
    expect(html).not.toContain('>Đủ thông tin<');
    expect(html).toContain('Chờ bổ sung');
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

  it('disables historical forms after the latest Sami message closes the draft', async () => {
    const controller = new ChatController({
      create: async () => ({ chat_id: 'c1', messages: [sami('old', 1, draft), sami('closed', 3, null)] }),
      post: async () => { throw new Error('unused'); }, history: async () => ({ items: [], next_cursor: null, has_more: false }), close: async () => {},
    });
    await controller.open();
    const html = renderToStaticMarkup(<ChatPanel controller={controller} state={controller.getSnapshot()} />);
    expect(html).toContain('Phiếu chuyển tiền');
    expect(html).toMatch(/<button type="submit" disabled="">Gửi thay đổi/);
  });

  it('allows editing only the latest card when consecutive Sami messages carry the same version', async () => {
    const controller = new ChatController({
      create: async () => ({
        chat_id: 'c1',
        messages: [sami('earlier', 1, draft), sami('latest', 3, draft)],
      }),
      post: async () => { throw new Error('unused'); },
      history: async () => ({ items: [], next_cursor: null, has_more: false }),
      close: async () => {},
    });
    await controller.open();
    const html = renderToStaticMarkup(
      <ChatPanel controller={controller} state={controller.getSnapshot()} />,
    );
    const cards = html.match(/<article\b[\s\S]*?<\/article>/g)!;
    const bankInput = /<input[^>]*placeholder="Mã ngân hàng, ví dụ VCB"[^>]*disabled/;
    expect(cards).toHaveLength(2);
    expect(cards[0]).toMatch(bankInput);
    expect(cards[1]).not.toMatch(bankInput);
  });
});
