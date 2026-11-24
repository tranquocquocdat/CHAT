import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { MobileTopupSlip, topupEditInput } from './MobileTopupSlip';
import { MessageBlocks, amountSuggestionInput } from './ChatPanel';
import type { TopupDraft } from './types';

const draft: TopupDraft = {
  task_type: 'mobile.topup',
  draft_id: 'topup-1',
  version: 2,
  status: 'PENDING_CONFIRM',
  phone_number: '0981234567',
  provider_code: 'VIETTEL',
  provider_name: 'Viettel',
  amount: 50000,
  fee: 0,
  total_amount: 50000,
  source_account: { ref: 'source-demo', display: 'SacomPay •• 6789' },
  missing_fields: [],
};

describe('mobile topup review', () => {
  it('fences quick topup amounts to their rendered draft and version', () => {
    expect(
      amountSuggestionInput(
        { type: 'amount_suggestions', draft_id: 'old', version: 2, values: [50000] },
        50000,
        true,
      ),
    ).toEqual({
      type: 'ACTION',
      action: { type: 'EDIT_DRAFT', draft_id: 'old', version: 2, changes: { amount: 50000 } },
    });
  });
  it('renders topup data with no transfer fields or enabled payment action', () => {
    const html = renderToStaticMarkup(<MobileTopupSlip draft={draft} onSupplement={() => {}} />);
    expect(html).toContain('Phiếu nạp tiền');
    expect(html).toContain('0981234567');
    expect(html).toContain('Viettel');
    expect(html).toContain('Phí');
    expect(html).toContain('Tổng tiền');
    expect(html).not.toContain('Người nhận');
    expect(html).not.toContain('Xác nhận thanh toán');
    expect(html).toContain('step="1"');
  });
  it('does not mark balance or limit failures ready just because fields are complete', () => {
    const html = renderToStaticMarkup(
      <MobileTopupSlip draft={{ ...draft, status: 'PENDING_INPUT' }} onSupplement={() => {}} />,
    );
    expect(html).not.toContain('Đủ thông tin');
    expect(html).toContain('Kiểm tra lại');
  });
  it('creates versioned local edit actions with only topup fields', () => {
    const input = topupEditInput(draft, {
      phone_number: '0912345678',
      amount: '100000',
      source_account_ref: 'source-reserve',
    });
    expect(input).toEqual({
      type: 'ACTION',
      action: {
        type: 'EDIT_DRAFT',
        draft_id: 'topup-1',
        version: 2,
        changes: {
          phone_number: '0912345678',
          amount: 100000,
          source_account_ref: 'source-reserve',
        },
      },
    });
    expect(
      topupEditInput(draft, {
        phone_number: '0981234567',
        amount: '50000',
        source_account_ref: 'source-demo',
      }),
    ).toBeNull();
  });
  it('disables stale cards and suggestions using the shared active draft marker', () => {
    const html = renderToStaticMarkup(
      <MessageBlocks
        blocks={[
          { type: 'topup_draft', draft },
          { type: 'amount_suggestions', draft_id: 'topup-1', version: 1, values: [50000] },
        ]}
        latestDraft={{ draft_id: 'topup-1', version: 3 }}
        disabled={false}
        onAction={() => {}}
      />,
    );
    expect(html).toContain('Phiếu nạp tiền');
    expect(html).toContain('disabled');
    expect(html).not.toContain('Người nhận');
  });
});
