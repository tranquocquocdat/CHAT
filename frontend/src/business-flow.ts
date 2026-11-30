import { reviewReady } from './response-model';
import type { TaskDraft } from './types';

/** Never treat apparent completeness as server approval. */
export function canConfirm(draft: TaskDraft | null): draft is TaskDraft {
  if (!draft || draft.status !== 'PENDING_CONFIRM' || draft.missingFields.length) return false;
  if (
    !draft.draftId ||
    !Number.isSafeInteger(draft.version) ||
    draft.version < 1 ||
    !Number.isSafeInteger(draft.amount) ||
    draft.amount! <= 0
  )
    return false;
  if (draft.taskType === 'transfer.domestic') return reviewReady(draft);
  return (
    !!draft.sourceAccount?.ref &&
    !!draft.sourceAccount.display &&
    /^0\d{9}$/.test(draft.phoneNumber || '') &&
    !!draft.providerCode &&
    !!draft.providerName &&
    Number.isSafeInteger(draft.amount) &&
    draft.amount! > 0 &&
    Number.isSafeInteger(draft.fee) &&
    draft.fee >= 0 &&
    Number.isSafeInteger(draft.totalAmount) &&
    draft.totalAmount === draft.amount! + draft.fee
  );
}

export function missingFieldHints(draft: TaskDraft): string[] {
  const labels: Record<string, string> = {
    bank_code: 'Ng?n h?ng th? h??ng',
    account_no: 'S? t?i kho?n th? h??ng',
    phone_number: 'S? ?i?n tho?i c?n n?p',
    source_account: 'T?i kho?n ngu?n',
    beneficiary_name: 'Vui l?ng ki?m tra ng?n h?ng v? s? t?i kho?n ?? x?c minh t?n ng??i nh?n',
    provider_code: 'Vui l?ng ki?m tra s? ?i?n tho?i ?? x?c ??nh nh? m?ng',
    bank: 'Ngân hàng thụ hưởng',
    bankCode: 'Ngân hàng thụ hưởng',
    targetBank: 'Ngân hàng thụ hưởng',
    accountNo: 'Số tài khoản thụ hưởng',
    targetAccount: 'Số tài khoản thụ hưởng',
    amount: draft.taskType === 'mobile.topup' ? 'Mệnh giá nạp điện thoại' : 'Số tiền cần chuyển',
    phoneNumber: 'Số điện thoại cần nạp',
    sourceAccount: 'Tài khoản nguồn',
    beneficiaryName: 'Vui lòng kiểm tra ngân hàng và số tài khoản để xác minh tên người nhận',
    providerCode: 'Vui lòng kiểm tra số điện thoại để xác định nhà mạng',
    reference: 'Nội dung chuyển tiền',
  };
  return [
    ...new Set(
      draft.missingFields.map((field) => labels[field] || 'Thông tin cần kiểm tra lại trên phiếu'),
    ),
  ];
}
