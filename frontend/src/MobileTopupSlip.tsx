import { ACTION_TYPE, DRAFT_STATUS, MESSAGE_TYPE } from './constants';
import { useState, type FormEvent } from 'react';
import type { DraftChanges, SendInput, SourceAccountOption, TopupDraft } from './types';

const money = (value: number) => new Intl.NumberFormat('vi-VN').format(value) + ' đ';
type TopupForm = { phone_number: string; amount: string; source_account_ref: string };

export function topupEditInput(draft: TopupDraft, values: TopupForm): SendInput | null {
  const changes: DraftChanges = {};
  const phone = values.phone_number.trim();
  if (phone && phone !== draft.phone_number) changes.phone_number = phone;
  const amount = Number(values.amount);
  if (values.amount.trim() && Number.isSafeInteger(amount) && amount > 0 && amount !== draft.amount)
    changes.amount = amount;
  if (values.source_account_ref && values.source_account_ref !== draft.source_account?.ref)
    changes.source_account_ref = values.source_account_ref;
  if (
    Object.keys(changes).length === 0 &&
    draft.status !== DRAFT_STATUS.CONFIRM &&
    draft.missing_fields.length === 0 &&
    draft.amount !== null
  )
    changes.amount = draft.amount;
  return Object.keys(changes).length
    ? {
        type: MESSAGE_TYPE.ACTION,
        action: {
          type: ACTION_TYPE.EDIT,
          draft_id: draft.draft_id,
          version: draft.version,
          changes,
        },
      }
    : null;
}

export function MobileTopupSlip({
  draft,
  accounts = [],
  disabled = false,
  onSupplement,
}: {
  draft: TopupDraft;
  accounts?: SourceAccountOption[];
  disabled?: boolean;
  onSupplement?: (input: SendInput) => void;
}) {
  const ready = draft.status === DRAFT_STATUS.CONFIRM && draft.missing_fields.length === 0;
  const [values, setValues] = useState<TopupForm>({
    phone_number: draft.phone_number || '',
    amount: draft.amount === null ? '' : String(draft.amount),
    source_account_ref: draft.source_account?.ref || '',
  });
  const input = topupEditInput(draft, values);
  const sources = accounts.length
    ? accounts
    : draft.source_account
      ? [{ ...draft.source_account, balance: 0 }]
      : [];
  const change = (key: keyof TopupForm, value: string) =>
    setValues((current) => ({ ...current, [key]: value }));
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (input && !disabled) onSupplement?.(input);
  };
  return (
    <section
      className={`transfer-slip topup-slip ${ready ? 'ready' : ''}`}
      aria-label={`Phiếu nạp tiền phiên bản ${draft.version}`}
    >
      <div className="slip-heading">
        <strong>Phiếu nạp tiền</strong>
        <span className="draft-badge">{ready ? 'Đủ thông tin' : 'Chờ kiểm tra'}</span>
      </div>
      <div className="slip-amount">
        <span>Mệnh giá</span>
        <strong>{draft.amount === null ? 'Chưa chọn mệnh giá' : money(draft.amount)}</strong>
      </div>
      <dl className="slip-details">
        <div>
          <dt>Số điện thoại</dt>
          <dd>{draft.phone_number || 'Chờ bổ sung'}</dd>
        </div>
        <div>
          <dt>Nhà mạng</dt>
          <dd>{draft.provider_name || 'Chờ xác định'}</dd>
        </div>
        <div>
          <dt>Tài khoản nguồn</dt>
          <dd>{draft.source_account?.display || 'Chờ lựa chọn'}</dd>
        </div>
        <div>
          <dt>Phí</dt>
          <dd>{money(draft.fee)}</dd>
        </div>
        <div>
          <dt>Tổng tiền</dt>
          <dd>{draft.total_amount === null ? 'Chờ xác định' : money(draft.total_amount)}</dd>
        </div>
      </dl>
      <details className="topup-editor">
        <summary>Chỉnh sửa thông tin</summary>
        <form className="supplement-form" onSubmit={submit}>
          <fieldset disabled={disabled || !onSupplement}>
            <label>
              Số điện thoại
              <input
                type="tel"
                value={values.phone_number}
                onChange={(e) => change('phone_number', e.target.value)}
                placeholder="Ví dụ 0981234567"
              />
            </label>
            <label>
              Mệnh giá
              <input
                type="number"
                inputMode="numeric"
                min="1"
                step="1"
                value={values.amount}
                onChange={(e) => change('amount', e.target.value)}
                placeholder="Ví dụ 50000"
              />
            </label>
            <label>
              Tài khoản nguồn
              <select
                value={values.source_account_ref}
                onChange={(e) => change('source_account_ref', e.target.value)}
              >
                {!sources.length && <option value="">Chưa có tài khoản khả dụng</option>}
                {sources.map((source) => (
                  <option key={source.ref} value={source.ref}>
                    {source.display}
                    {accounts.length ? ` · ${money(source.balance)}` : ''}
                  </option>
                ))}
              </select>
            </label>
            <button type="submit" disabled={!input}>
              {ready ? 'Cập nhật phiếu' : 'Kiểm tra lại'}
            </button>
          </fieldset>
        </form>
      </details>
      <div className="slip-footer">Phiếu kiểm tra · Chưa thực hiện nạp tiền</div>
    </section>
  );
}
