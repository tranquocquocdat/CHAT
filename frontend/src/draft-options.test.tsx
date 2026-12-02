import { expect, it } from 'vitest';
import { renderToStaticMarkup } from 'react-dom/server';
import { Message } from './ChatPanel';
import { DraftRequirements } from './DraftRequirements';

it('does not repeat hints for a transfer with only amount missing', () => {
  const transfer = { ...draft, taskType: 'transfer.domestic', missingFields: ['amount'] } as TaskDraft;
  expect(renderToStaticMarkup(<DraftRequirements draft={transfer} />)).toBe('');
  expect(renderToStaticMarkup(<DraftRequirements draft={draft} />)).toBe('');
});
import { amountInput, beneficiaryInput } from './DraftChoices';
import type { ChatMessage, TaskDraft } from './types';

const draft = {
  draftId: 'd1', version: 2, status: 'PENDING_INPUT', sourceAccount: null,
  amount: null, missingFields: ['amount'], taskType: 'mobile.topup',
  phoneNumber: '0981234567', providerCode: 'VIETTEL', providerName: 'Viettel',
  fee: 0, totalAmount: null, amountOptions: [50000, 100000], defaultAmount: 100000,
} as TaskDraft;
function html(value: TaskDraft, disabled = false) {
  const item: ChatMessage = { messageId: 's1', createdAt: '2026-12-01T00:00:00Z', role: 'SAMI', text: 'Bạn hãy chọn', draft: value };
  return renderToStaticMarkup(<Message item={item} disabled={disabled} />);
}
it('shows denomination hints without filling or submitting a form', () => {
  const output = html(draft);
  expect(output).toContain('100.000');
  expect(output).toContain('gợi ý');
  expect(output).toContain('Mệnh giá (VND)');
  expect(output).not.toContain('<form');
  expect(draft.amount).toBeNull();
});

it('asks for the phone before offering denominations and does not duplicate the full missing-fields text', () => {
  const missingPhone = { ...draft, phoneNumber: null, providerCode: null, missingFields: ['phone_number', 'amount'] } as TaskDraft;
  expect(html(missingPhone)).not.toContain('amount-choices');
  expect(renderToStaticMarkup(<DraftRequirements draft={missingPhone} />)).toBe('');
  const unresolvedProvider = { ...draft, providerCode: null, missingFields: ['provider_code', 'amount'] } as TaskDraft;
  expect(html(unresolvedProvider)).not.toContain('amount-choices');
});
it('shows saved recipient choices only from the returned transfer snapshot', () => {
  const transfer = { ...draft, taskType: 'transfer.domestic', targetBank: null,
    targetAccount: null, beneficiaryName: null, transferContent: null,
    beneficiaryOptions: [{ displayName: 'Mẹ', bankCode: '970436', bankName: 'Vietcombank', accountNo: '0012345678' }],
  } as TaskDraft;
  expect(html(transfer)).toContain('Vietcombank');
  expect(html(transfer)).toContain('0012345678');
  expect(html(transfer, true)).not.toContain('beneficiary-choices');
  expect(html(transfer, true)).toContain('Bạn hãy chọn');
});
it('creates typed choices without modifying the draft', () => {
  expect(amountInput(draft, 50000)).toEqual({ draftId: draft.draftId, version: draft.version, changes: { amount: 50000 } });
  const option = { displayName: 'Name', bankCode: '970436', bankName: 'Vietcombank', accountNo: '0012345678' };
  expect(beneficiaryInput(draft, option)).toEqual({ draftId: draft.draftId, version: draft.version, changes: { bankCode: option.bankCode, accountNo: option.accountNo } });
  expect(draft.amount).toBeNull();
});

it('hides denominations once filled even if another field is still missing', () => {
  expect(html({ ...draft, amount: 100000, missingFields: ['phone_number'] })).not.toContain('amount-choices');
  expect(html(draft, true)).not.toContain('amount-choices');
});

it('does not duplicate the Chat explanation when all three transfer details are missing', () => {
  const transfer = { ...draft, taskType: 'transfer.domestic', missingFields: ['bank', 'account_no', 'amount'] } as TaskDraft;
  expect(renderToStaticMarkup(<DraftRequirements draft={transfer} />)).toBe('');
});
