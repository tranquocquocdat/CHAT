import type { BeneficiaryOption, EditDraftInput, TaskDraft } from './types';
import './draft-choices.css';

export function amountInput(draft: TaskDraft, amount: number): EditDraftInput {
  return { draftId: draft.draftId, version: draft.version, changes: { amount } };
}

export function beneficiaryInput(draft: TaskDraft, option: BeneficiaryOption): EditDraftInput {
  return { draftId: draft.draftId, version: draft.version, changes: { bankCode: option.bankCode, accountNo: option.accountNo } };
}

export function DraftChoices({ draft, disabled, onSelect }: {
  draft: TaskDraft;
  disabled: boolean;
  onSelect?: (input: EditDraftInput) => void;
}) {
  if (draft.status !== 'PENDING_INPUT') return null;
  if (draft.taskType === 'transfer.domestic') {
    const options = draft.beneficiaryOptions || [];
    if (!options.length || (draft.targetBank && draft.targetAccount)) return null;
    return <div className="draft-choices recipient-picker" aria-label="Lựa chọn người thụ hưởng">
      <p>Chọn người thụ hưởng</p>
      <div className="beneficiary-choices">{options.map(option =>
        <button type="button" key={`${option.bankCode}:${option.accountNo}`}
          disabled={disabled || !onSelect}
          onClick={() => onSelect?.(beneficiaryInput(draft, option))}>
          <span className="recipient-bank-mark" aria-hidden="true">{option.bankName.slice(0, 2).toUpperCase()}</span>
          <span className="recipient-copy"><strong>{option.displayName}</strong>
          <span>{option.accountNo} <i aria-hidden="true">|</i> {option.bankName}</span></span>
        </button>)}</div>
    </div>;
  }
  const amounts = draft.amountOptions || [];
  if (!amounts.length || draft.amount !== null || !draft.phoneNumber || !draft.providerCode) return null;
  return <div className="draft-choices amount-picker" aria-label="Lựa chọn mệnh giá nạp">
    <p>Mệnh giá (VND)</p>
    <div className="amount-choices">{amounts.map(amount => {
      const suggested = amount === draft.defaultAmount;
      const label = new Intl.NumberFormat('vi-VN').format(amount);
      return <button type="button" key={amount} className={suggested ? 'suggested' : ''}
        aria-label={`${label} đồng${suggested ? ' (gợi ý)' : ''}`}
        disabled={disabled || !onSelect}
        onClick={() => onSelect?.(amountInput(draft, amount))}>
        {suggested && <span className="amount-pattern" aria-hidden="true">
          <span className="amount-vein-stroke"><img src="/assets/figma-sami/amount-vein-stroke.svg" alt="" /></span>
          <span className="amount-vein"><img src="/assets/figma-sami/amount-vein.svg" alt="" /></span>
        </span>}
        <strong>{label}</strong>{suggested && <small>gợi ý</small>}
      </button>;
    })}</div>
  </div>;
}
