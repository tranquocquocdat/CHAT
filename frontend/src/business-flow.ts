import { reviewReady } from './response-model';
import type { TaskDraft } from './types';

/** Never treat apparent completeness as server approval. */
export function canConfirm(draft: TaskDraft | null): draft is TaskDraft {
  if (!draft || draft.status !== 'PENDING_CONFIRM' || draft.missing_fields.length) return false;
  if (
    !draft.draft_id ||
    !Number.isSafeInteger(draft.version) ||
    draft.version < 1 ||
    !Number.isSafeInteger(draft.amount) ||
    draft.amount! <= 0
  )
    return false;
  if (draft.task_type === 'transfer.domestic') return reviewReady(draft);
  return (
    !!draft.source_account?.ref &&
    !!draft.source_account.display &&
    /^0\d{9}$/.test(draft.phone_number || '') &&
    !!draft.provider_code &&
    !!draft.provider_name &&
    Number.isSafeInteger(draft.amount) &&
    draft.amount! > 0 &&
    Number.isSafeInteger(draft.fee) &&
    draft.fee >= 0 &&
    Number.isSafeInteger(draft.total_amount) &&
    draft.total_amount === draft.amount! + draft.fee
  );
}

export function missingFieldHints(draft: TaskDraft): string[] {
  const labels: Record<string, string> = {
    bank: 'Ngân hàng thụ hưởng',
    bank_code: 'Ngân hàng thụ hưởng',
    target_bank: 'Ngân hàng thụ hưởng',
    account_no: 'Số tài khoản thụ hưởng',
    target_account: 'Số tài khoản thụ hưởng',
    amount: draft.task_type === 'mobile.topup' ? 'Mệnh giá nạp điện thoại' : 'Số tiền cần chuyển',
    phone_number: 'Số điện thoại cần nạp',
    source_account: 'Tài khoản nguồn',
    beneficiary_name: 'Vui lòng kiểm tra ngân hàng và số tài khoản để xác minh tên người nhận',
    provider_code: 'Vui lòng kiểm tra số điện thoại để xác định nhà mạng',
    reference: 'Nội dung chuyển tiền',
  };
  return [
    ...new Set(
      draft.missing_fields.map((field) => labels[field] || 'Thông tin cần kiểm tra lại trên phiếu'),
    ),
  ];
}
