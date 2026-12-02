import { useEffect, useRef, useState } from 'react';
import { canConfirm, missingFieldHints } from './business-flow';
import { supplementInput, type DraftFormValues } from './response-model';
import type { Bank, EditDraftInput, SourceAccountOption, TaskDraft } from './types';
import './business-confirmation.css';

const money = (amount: number) => new Intl.NumberFormat('vi-VN').format(amount);

/** Destination business screen for the demo; no financial command is sent. */
export function BusinessConfirmation({
  draft,
  banks = [],
  accounts = [],
  disabled = false,
  feedback,
  onRetry,
  onBack,
  onEdit,
  onConfirm,
  processing = false,
}: {
  draft: TaskDraft;
  banks?: Bank[];
  accounts?: SourceAccountOption[];
  disabled?: boolean;
  feedback?: string | null;
  onRetry?: () => void;
  onBack: () => void;
  onEdit: (input: EditDraftInput) => void;
  onConfirm?: () => void;
  processing?: boolean;
}) {
  const [acknowledged, setAcknowledged] = useState(false);
  const [editing, setEditing] = useState(false);
  const [values, setValues] = useState<DraftFormValues>({
    bankCode: draft.taskType === 'transfer.domestic' ? draft.targetBank?.code || '' : '',
    accountNo: draft.taskType === 'transfer.domestic' ? draft.targetAccount || '' : '',
    amount: draft.amount === null ? '' : String(draft.amount),
    reference: draft.taskType === 'transfer.domestic' ? draft.transferContent || '' : '',
    sourceAccountRef: draft.sourceAccount?.ref || '',
    phoneNumber: draft.taskType === 'mobile.topup' ? draft.phoneNumber || '' : '',
  });
  const heading = useRef<HTMLHeadingElement>(null);
  const transfer = draft.taskType === 'transfer.domestic';
  const sourceAccount = accounts.find(account => account.ref === draft.sourceAccount?.ref);
  const missing = missingFieldHints(draft);
  const changes = supplementInput(draft, values);
  const update = (key: keyof DraftFormValues, value: string) =>
    setValues((current) => ({ ...current, [key]: value }));
  useEffect(() => {
    heading.current?.focus();
    const escape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onBack();
    };
    document.addEventListener('keydown', escape);
    return () => document.removeEventListener('keydown', escape);
  }, [onBack]);
  return (
    <section
      className={`business-confirmation ${transfer ? 'transfer-review' : ''}`}
      role="dialog"
      aria-modal="true"
      aria-label={transfer ? 'Xác nhận chuyển tiền' : 'Xác nhận nạp điện thoại'}
    >
      <img className="business-background" src={transfer ? '/assets/figma-sami/transfer-background.svg' : '/assets/figma-sami/confirmation-bg.svg'} alt="" />
      <header className="business-heading">
        <h2 ref={heading} tabIndex={-1}>
          {transfer ? 'Chuyển tiền' : 'Nạp điện thoại'}
        </h2>
        <button type="button" onClick={onBack} aria-label="Đóng màn xác nhận">
          <img src={transfer ? '/assets/figma-sami/back.svg' : '/assets/figma-sami/confirmation-close.svg'} alt="" />
        </button>
      </header>
      <div className="business-content">
        <div className="business-amount">
          <p>{transfer ? 'Số tiền muốn chuyển' : 'Mệnh giá nạp điện thoại'}</p>
          <strong>
            {draft.amount === null ? 'Chưa đủ thông tin' : money(draft.amount)}
            <small>VND</small>
          </strong>
        </div>
        {missing.length > 0 && (
          <div className="business-feedback" role="note" aria-label="Thông tin cần bổ sung">
            <p>Quý khách chỉnh sửa thông tin bên dưới để Sami kiểm tra lại:</p>
            <ul>{missing.map((hint) => <li key={hint}>{hint}</li>)}</ul>
          </div>
        )}
        {feedback && (
          <div className="business-feedback" role="status">
            <p>{feedback}</p>
            {onRetry && (
              <button className="business-edit-submit" type="button" onClick={onRetry}>
                Thử lại kiểm tra
              </button>
            )}
          </div>
        )}
        {transfer && <section className="transfer-summary" aria-label="Thông tin chuyển tiền">
          <button className="transfer-recipient" type="button" onClick={() => setEditing(true)} disabled={disabled}>
            <span className="recipient-bank-mark" aria-hidden="true">{draft.targetBank?.name.slice(0, 2).toUpperCase()}</span>
            <span><strong>{draft.beneficiaryName}</strong><small>{draft.targetAccount} <i aria-hidden="true">|</i> {draft.targetBank?.name}</small></span>
            <img className="review-chevron" src="/assets/figma-sami/chevron-right.svg" alt="" />
          </button>
          <button className="transfer-source" type="button" onClick={() => setEditing(true)} disabled={disabled}>
            <span><small>Nguồn tiền <i aria-hidden="true">|</i> {draft.sourceAccount?.display}</small>
              <strong>{sourceAccount
                ? money(sourceAccount.balance) + ' VND'
                : draft.sourceAccount?.display}</strong></span>
            <img className="review-chevron" src="/assets/figma-sami/chevron-right.svg" alt="" />
          </button>
          <button className="transfer-reference" type="button" onClick={() => setEditing(true)} disabled={disabled}>
            <span><small>Nội dung</small><strong>{draft.transferContent || '—'}</strong></span>
            <img className="review-chevron" src="/assets/figma-sami/chevron-right.svg" alt="" />
          </button>
        </section>}
        {!transfer && <dl className="business-details">
          <div>
            <dt>Từ tài khoản</dt>
            <dd>{draft.sourceAccount?.display}</dd>
          </div>
            <>
              <div>
                <dt>Số điện thoại</dt>
                <dd>{draft.phoneNumber}</dd>
                <dd className="business-secondary">{draft.providerName}</dd>
              </div>
              <div>
                <dt>Phí</dt>
                <dd>{money(draft.fee)} VND</dd>
              </div>
              <div>
                <dt>Tổng tiền</dt>
                <dd>{draft.totalAmount === null ? '—' : money(draft.totalAmount)} VND</dd>
              </div>
            </>

        </dl>}
        {!transfer && <aside className="business-sami-note">
          <img
            className="business-note-glow"
            src="/assets/figma-sami/confirmation-glow.svg"
            alt=""
          />
          <div>
            <img className="business-orb" src="/assets/figma-sami/sami-orb.png" alt="" />
            <span>SAMI hỗ trợ</span>
          </div>
          <p>
            Sami đã điền sẵn thông tin từ cuộc trò chuyện. Quý khách kiểm tra kỹ trước khi xác nhận.
          </p>
        </aside>}
        {(
          <section className="business-edit">
            <button
              className="business-edit-toggle"
              type="button"
              aria-expanded={editing}
              onClick={() => setEditing((current) => !current)}
            >
              {editing ? 'Ẩn chỉnh sửa' : transfer ? 'Sửa người thụ hưởng hoặc số tiền' : 'Sửa số điện thoại hoặc mệnh giá'}
            </button>
            {editing && (
              <form
                className="business-edit-form"
                onSubmit={(event) => {
                  event.preventDefault();
                  if (changes && !disabled) onEdit(changes);
                }}
              >
                <label>
                  Tài khoản nguồn
                  <select
                    value={values.sourceAccountRef}
                    disabled={disabled}
                    onChange={(event) => update('sourceAccountRef', event.target.value)}
                  >
                    {draft.sourceAccount &&
                      !accounts.some((account) => account.ref === draft.sourceAccount?.ref) && (
                        <option value={draft.sourceAccount.ref}>{draft.sourceAccount.display}</option>
                      )}
                    {accounts.map((account) => (
                      <option key={account.ref} value={account.ref}>
                        {account.display} · Số dư {money(account.balance)}
                      </option>
                    ))}
                  </select>
                </label>
                {transfer && <><label>
                  Ngân hàng thụ hưởng
                  {banks.length ? (
                    <select
                      value={values.bankCode}
                      disabled={disabled}
                      onChange={(event) => update('bankCode', event.target.value)}
                    >
                      <option value="">Chọn ngân hàng</option>
                      {draft.targetBank &&
                        !banks.some((bank) => bank.code === draft.targetBank?.code) && (
                          <option value={draft.targetBank.code}>{draft.targetBank.name}</option>
                        )}
                      {banks.map((bank) => (
                        <option key={bank.code} value={bank.code}>
                          {bank.name}
                        </option>
                      ))}
                    </select>
                  ) : (
                    <input
                      value={values.bankCode}
                      maxLength={32}
                      placeholder="Mã ngân hàng, ví dụ VCB"
                      disabled={disabled}
                      onChange={(event) => update('bankCode', event.target.value)}
                    />
                  )}
                </label>
                <label>
                  Số tài khoản người nhận
                  <input
                    value={values.accountNo}
                    inputMode="text"
                    maxLength={34}
                    disabled={disabled}
                    onChange={(event) => update('accountNo', event.target.value)}
                  />
                </label>
                </>}
                {!transfer && <label>Số điện thoại<input value={values.phoneNumber} disabled={disabled} onChange={event => update('phoneNumber', event.target.value)} /></label>}
                <label>
                  {transfer ? 'Số tiền (VND)' : 'Mệnh giá (VND)'}
                  <input
                    value={values.amount}
                    inputMode="numeric"
                    disabled={disabled}
                    onChange={(event) => update('amount', event.target.value)}
                  />
                </label>
                {draft.taskType === 'transfer.domestic' && draft.beneficiaryName && (
                  <small className="business-edit-note">
                    Tên thụ hưởng được tra cứu lại theo ngân hàng và số tài khoản; không sửa tên
                    trực tiếp.
                  </small>
                )}
                {transfer && <label>
                  Nội dung chuyển tiền
                  <input
                    value={values.reference}
                    disabled={disabled}
                    onChange={(event) => update('reference', event.target.value)}
                  />
                </label>
                }
                <button className="business-edit-submit" type="submit" disabled={!changes || disabled}>
                  {disabled ? 'Đang kiểm tra...' : 'Kiểm tra thay đổi'}
                </button>
              </form>
            )}
          </section>
        )}
        {acknowledged && (
          <div className="business-demo-result" role="status">
            <strong>Đã xác nhận thông tin demo.</strong>
            <p>
              Chưa gửi lệnh {transfer ? 'chuyển tiền' : 'nạp điện thoại'} và chưa trừ tiền tài
              khoản.
            </p>
          </div>
        )}
      </div>
      <footer className="business-actions">
        <p role="status">{processing ? 'Đang xử lý giả lập. Sami sẽ đưa bạn về chat sau khoảng 3 giây.' : 'DEMO · Giả lập kết quả, chưa thực hiện giao dịch thật.'}</p>
        <button
          className="business-confirm-button"
          type="button"
          disabled={disabled || !!changes || !canConfirm(draft) || acknowledged}
          onClick={() => onConfirm ? onConfirm() : setAcknowledged(true)}
        >
          {processing ? 'Đang xử lý giao dịch...' : transfer ? 'Xác nhận giao dịch (demo)' : 'Xác nhận nạp điện thoại (demo)'}
        </button>
        <button className="business-back-button" type="button" onClick={onBack}>
          Quay lại chat
        </button>
      </footer>
    </section>
  );
}
