import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { ChatPanel, TransferSlip, MessageBlocks } from './ChatPanel';
import { ApiError, ChatController } from './chat-state';
import type { Draft } from './types';
import { supplementInput } from './response-model';

const draft: Draft = {
  draft_id: 'd1',
  version: 2,
  status: 'PENDING_CONFIRM',
  source_account: { ref: 'source-demo', display: 'SacomPay •• 6789' },
  target_bank: { code: '970436', name: 'Vietcombank' },
  target_account: '0123456789',
  beneficiary_name: 'NGUYEN THI LAN',
  amount: 500000,
  transfer_content: 'Chuyen tien Sami',
  missing_fields: [],
  review_ready: true,
  field_states: { beneficiary_name: 'verified' },
  sources: { account_no: 'qr' },
};
describe('backend response presentation', () => {
  it('renders and edits the basic payload without decoration, balance lists or button config', () => {
    const basic: Draft = {
      draft_id: 'basic',
      version: 1,
      status: 'PENDING_CONFIRM',
      source_account: { ref: 'source-demo', display: 'SacomPay' },
      target_bank: { code: '970436', name: 'Vietcombank' },
      target_account: '0123456789',
      beneficiary_name: 'NGUYEN THI LAN',
      amount: 500000,
      transfer_content: 'Tien cho',
      missing_fields: [],
    };
    expect(renderToStaticMarkup(<TransferSlip draft={basic} onSupplement={() => {}} />)).toContain(
      'Chỉnh sửa thông tin',
    );
    const incomplete = renderToStaticMarkup(
      <TransferSlip
        draft={{ ...basic, status: 'PENDING_INPUT', amount: null, missing_fields: ['amount'] }}
        onSupplement={() => {}}
      />,
    );
    expect(incomplete).toContain('Chưa có số tiền');
    expect(incomplete).not.toContain('supplement-form');
  });
  it('uses the separately loaded bank catalog instead of draft data', () => {
    const html = renderToStaticMarkup(
      <TransferSlip
        draft={draft}
        banks={[{ code: '970407', name: 'Techcombank from catalog API' }]}
        onSupplement={() => {}}
      />,
    );
    expect(html).toContain('<option value="970407">Techcombank from catalog API</option>');
    const fallback = renderToStaticMarkup(<TransferSlip draft={draft} onSupplement={() => {}} />);
    expect(fallback).toContain('placeholder="Mã ngân hàng, ví dụ VCB"');
  });
  it('renders supported quick replies and disables unsupported handoff or pending choices', () => {
    const options = [
      { id: 'qr:transfer_text', label: 'Chuyển tiền bằng tin nhắn', enabled: true },
      { id: 'qr:handoff', label: 'Gặp nhân viên', enabled: false },
    ];
    const html = renderToStaticMarkup(
      <MessageBlocks
        blocks={[{ type: 'quick_replies', options }]}
        disabled={false}
        onAction={() => {}}
      />,
    );
    expect(html).toContain('Chuyển tiền bằng tin nhắn');
    expect(html).toMatch(/<button[^>]*disabled[^>]*>Gặp nhân viên/);
    expect(html).not.toContain('qr:transfer_text');
    const pending = renderToStaticMarkup(
      <MessageBlocks
        blocks={[{ type: 'quick_replies', options }]}
        disabled={true}
        onAction={() => {}}
      />,
    );
    expect(pending).toMatch(/<button[^>]*disabled[^>]*>Chuyển tiền bằng tin nhắn/);
  });
  it('builds a typed draft edit with changed fields and preserves leading-zero accounts', () => {
    expect(
      supplementInput(draft, {
        bank_code: '970418',
        account_no: '0011223344',
        amount: '600000',
        reference: 'Tien cho',
        source_account_ref: 'source-savings',
      }),
    ).toEqual({
      type: 'ACTION',
      action: {
        type: 'EDIT_DRAFT',
        draft_id: 'd1',
        version: 2,
        changes: {
          bank_code: '970418',
          account_no: '0011223344',
          amount: 600000,
          reference: 'Tien cho',
          source_account_ref: 'source-savings',
        },
      },
    });
    expect(supplementInput(draft, { amount: '500000', reference: 'Chuyen tien Sami' })).toBeNull();
    expect(supplementInput(draft, { amount: '0' })).toBeNull();
    expect(supplementInput(draft, { account_no: '012ab!' })).toBeNull();
    expect(supplementInput(draft, { amount: '1.5' })).toBeNull();
    expect(supplementInput(draft, { amount: '9007199254740992' })).toBeNull();
    expect(supplementInput(draft, { bank_code: '' })).toBeNull();
    expect(supplementInput(draft, { source_account_ref: '' })).toBeNull();
    expect(supplementInput(draft, { reference: 'x'.repeat(191) })).toBeNull();
  });
  it('preserves virtual-account prefixes in draft edits and rejects invalid identifiers', () => {
    expect(supplementInput(draft, { bank_code: '546034', account_no: 'V0888309634187' })).toEqual({
      type: 'ACTION',
      action: {
        type: 'EDIT_DRAFT',
        draft_id: 'd1',
        version: 2,
        changes: { bank_code: '546034', account_no: 'V0888309634187' },
      },
    });
    for (const account_no of ['notanaccount', '12', 'ABC/123', 'A'.repeat(35) + '1'])
      expect(supplementInput(draft, { account_no })).toBeNull();
  });
  it('lets the current complete slip edit source, recipient and reference through the same form', () => {
    const html = renderToStaticMarkup(
      <TransferSlip
        draft={{
          ...draft,
          source_options: [{ ref: 'source-savings', display: 'Tiet kiem', balance: 1000000 }],
        }}
        onSupplement={() => {}}
      />,
    );
    expect(html).toContain('Chỉnh sửa thông tin');
    expect(html).toContain('Ngân hàng nhận');
    expect(html).toContain('Tài khoản nguồn');
    expect(html).toContain('Tiet kiem');
    expect(html).toContain('Nội dung chuyển tiền');
    expect(html).toContain('maxLength="190"');
  });
  it('renders verified recipient, source badge and a disabled demo confirmation', () => {
    const html = renderToStaticMarkup(<TransferSlip draft={draft} />);
    expect(html).toContain('Đủ thông tin');
    expect(html).toContain('NGUYEN THI LAN');
    expect(html).toContain('0123456789');
    expect(html).toContain('Từ mã QR');
    expect(html).toContain('disabled');
  });
  it('keeps a conflict draft incomplete even if all values are present', () => {
    const html = renderToStaticMarkup(
      <TransferSlip draft={{ ...draft, review_ready: false, field_states: { amount: 'error' } }} />,
    );
    expect(html).not.toContain('>Đủ thông tin<');
    expect(html).toContain('field-error');
  });
  it('renders bank/account recovery inputs and never fabricates a missing source', () => {
    const html = renderToStaticMarkup(
      <TransferSlip
        draft={{
          ...draft,
          status: 'PENDING_INPUT',
          review_ready: false,
          source_account: null,
          missing_fields: ['source_account'],
          field_states: { bank: 'error', account_no: 'error' },
        }}
        onSupplement={() => {}}
      />,
    );
    expect(html).toContain('Bổ sung thông tin');
    expect(html).toContain('Ngân hàng nhận');
    expect(html).toContain('Số tài khoản người nhận');
    expect(html).toContain('Chưa xác định');
    expect(html).not.toContain('SacomPay •• 6789');
  });
  it('renders amount quick replies and disables suggestions from old draft versions', () => {
    const html = renderToStaticMarkup(
      <MessageBlocks
        blocks={[
          { type: 'amount_suggestions', draft_id: 'd1', version: 1, values: [100000, 500000] },
        ]}
        latestDraft={draft}
        disabled={false}
        onAction={() => {}}
      />,
    );
    expect(html).toContain('Gợi ý số tiền');
    expect(html).toContain('disabled');
  });
  it('keeps amount-only supplementation in chat without opening the full edit form', () => {
    const incomplete: Draft = {
      ...draft,
      status: 'PENDING_INPUT',
      amount: null,
      missing_fields: ['amount'],
      review_ready: false,
      field_states: { amount: 'missing', beneficiary_name: 'verified' },
    };
    const html = renderToStaticMarkup(<TransferSlip draft={incomplete} onSupplement={() => {}} />);
    expect(html).toContain('Chưa có số tiền');
    expect(html).not.toContain('supplement-form');
    const invalid = renderToStaticMarkup(
      <TransferSlip
        draft={{ ...incomplete, field_states: { amount: 'error' } }}
        onSupplement={() => {}}
      />,
    );
    expect(invalid).toContain('supplement-form');
  });
  it('renders backend warning severity without exposing TB identifiers to customers', () => {
    const html = renderToStaticMarkup(
      <MessageBlocks
        blocks={[
          {
            type: 'notice',
            tb_code: 'TB-NEW-ACC-1',
            level: 'warning',
            content: 'Người nhận chưa có trong danh bạ',
          },
        ]}
        latestDraft={draft}
        disabled={false}
        onAction={() => {}}
      />,
    );
    expect(html).toContain('notice-warning');
    expect(html).toContain('Người nhận chưa có trong danh bạ');
    expect(html).not.toContain('TB-NEW-ACC-1');
  });
});

describe('session capabilities and active draft rendering', () => {
  const oldSlip = {
    message_id: 'old-slip',
    sequence: 2,
    role: 'SAMI' as const,
    created_at: '2026-11-16T08:00:00Z',
    active_draft: { draft_id: 'd1', version: 2 },
    blocks: [
      { type: 'transfer_draft' as const, draft },
      {
        type: 'option_list' as const,
        draft_id: 'd1',
        version: 2,
        options: [{ ref: 'option-1', label: 'Me', detail: 'VCB' }],
      },
    ],
  };
  it('does not revive a cancelled or risk-closed draft after older history arrives', async () => {
    const controller = new ChatController({
      create: async () => ({
        chat_id: 'c1',
        phase: 'CHAT',
        messages: [
          {
            message_id: 'closed',
            sequence: 5,
            role: 'SAMI',
            created_at: '2026-11-16T08:01:00Z',
            active_draft: null,
            blocks: [{ type: 'text', content: 'Da dong phieu' }],
          },
        ],
      }),
      history: async () => ({ items: [oldSlip], has_more: false, next_cursor: null }),
      close: async () => {},
      post: async () => {
        throw new Error('unexpected');
      },
    });
    await controller.open();
    await controller.loadHistory();
    const html = renderToStaticMarkup(
      <ChatPanel controller={controller} state={controller.getSnapshot()} />,
    );
    expect(html).toMatch(/<select[^>]*disabled/);
    expect(html).toMatch(/<button[^>]*disabled[^>]*><span class="option-avatar"/);
  });
  it('applies opening image capabilities and text limit to the composer', async () => {
    const controller = new ChatController({
      create: async () => ({
        chat_id: 'c1',
        phase: 'CHAT',
        messages: [],
        config: { image_enabled: false, image_limit_bytes: 1048576, text_limit: 500 },
      }),
      history: async () => ({ items: [], has_more: false, next_cursor: null }),
      close: async () => {},
      post: async () => {
        throw new Error('unexpected');
      },
    });
    await controller.open();
    const html = renderToStaticMarkup(
      <ChatPanel controller={controller} state={controller.getSnapshot()} />,
    );
    expect(html).toContain('maxLength="500"');
    expect(html).toMatch(/<button[^>]*class="attach-button"[^>]*disabled/);
    expect(html).toMatch(/<button[^>]*disabled[^>]*>Có số tiền/);
  });
  it('keeps the composer locked and presents the API message when opening is unavailable', async () => {
    const controller = new ChatController({
      create: async () => {
        throw new ApiError(503, 'SERVICE_UNAVAILABLE', 'Sami tam dung', true);
      },
      history: async () => ({ items: [], has_more: false, next_cursor: null }),
      close: async () => {},
      post: async () => {
        throw new Error('unexpected');
      },
    });
    await controller.open();
    const html = renderToStaticMarkup(
      <ChatPanel controller={controller} state={controller.getSnapshot()} />,
    );
    expect(html).toContain('Sami tam dung');
    expect(html).toMatch(/<textarea[^>]*disabled/);
  });
});
