import { describe, expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { MobileTopupSlip, topupEditInput } from './MobileTopupSlip';
import { DraftCard } from './ChatPanel';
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
  it('disables stale cards using the latest Sami draft', () => {
    const html = renderToStaticMarkup(
      <DraftCard
        draft={draft}
        latestDraft={{ ...draft, version: 3 }}
        disabled={false}
        onAction={() => {}}
      />,
    );
    expect(html).toContain('Phiếu nạp tiền');
    expect(html).toContain('disabled');
    expect(html).not.toContain('Người nhận');
  });
});
