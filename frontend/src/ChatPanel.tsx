import {
  ACTION_TYPE,
  CHAT_BLOCK,
  CHAT_LIMITS,
  DRAFT_STATUS,
  MESSAGE_ROLE,
  MESSAGE_TYPE,
} from './constants';
import { useEffect, useLayoutEffect, useRef, useState, type FormEvent } from 'react';
import type { ChatController, ChatState } from './chat-state';
import { Icon, SamiMark } from './icons';
import { MobileTopupSlip } from './MobileTopupSlip';
import type {
  ActiveDraft,
  Bank,
  Block,
  ChatMessage,
  Draft,
  SendInput,
  SourceAccountOption,
} from './types';
import { activeDraft, reviewReady, supplementInput, type DraftFormValues } from './response-model';

const money = (value: number) =>
  new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
    maximumFractionDigits: 0,
  }).format(value);

export function amountSuggestionInput(
  block: Extract<Block, { type: 'amount_suggestions' }>,
  value: number,
  topup: boolean,
): SendInput {
  return topup
    ? {
        type: MESSAGE_TYPE.ACTION,
        action: {
          type: ACTION_TYPE.EDIT,
          draft_id: block.draft_id,
          version: block.version,
          changes: { amount: value },
        },
      }
    : { type: MESSAGE_TYPE.TEXT, text: `${value} VND` };
}
const time = (date: string) =>
  new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit' }).format(new Date(date));
const fieldLabels: Record<string, string> = {
  bank: 'ngân hàng',
  bank_code: 'ngân hàng',
  target_bank: 'ngân hàng',
  account_no: 'số tài khoản',
  target_account: 'số tài khoản',
  amount: 'số tiền',
  beneficiary_name: 'tên người nhận',
  recipient: 'người nhận',
  source_account: 'tài khoản nguồn',
};

export function TransferSlip({
  draft,
  banks = [],
  accounts = [],
  disabled = false,
  onSupplement,
}: {
  draft: Draft;
  banks?: Bank[];
  accounts?: SourceAccountOption[];
  disabled?: boolean;
  onSupplement?: (input: SendInput) => void;
}) {
  const ready = reviewReady(draft);
  const [values, setValues] = useState<DraftFormValues>({
    bank_code: draft.target_bank?.code || '',
    account_no: draft.target_account || '',
    amount: draft.amount === null ? '' : String(draft.amount),
    reference: draft.transfer_content || '',
    source_account_ref: draft.source_account?.ref || '',
  });
  const states = draft.field_states || {};
  const amountOnly =
    draft.status === DRAFT_STATUS.INPUT &&
    draft.missing_fields.length === 1 &&
    draft.missing_fields[0] === 'amount' &&
    !Object.values(states).some((state) => state === 'error' || state === 'warning');
  const stateClass = (field: string) =>
    states[field] === 'error' ? 'field-error' : states[field] === 'warning' ? 'field-warning' : '';
  const sourceLabels: Record<string, string> = {
    qr: 'Từ mã QR',
    text: 'Từ tin nhắn',
    image: 'Từ chữ trong ảnh',
    beneficiary: 'Từ danh bạ',
    default: 'Mặc định',
    name_inquiry: 'Đã tra cứu tên chính thức',
    selection: 'Khách đã chọn',
  };
  const source = (field: string) =>
    draft.sources?.[field] && sourceLabels[draft.sources[field]] ? (
      <small className="field-source">{sourceLabels[draft.sources[field]]}</small>
    ) : null;
  const supplement = supplementInput(draft, values);
  const change = (field: keyof DraftFormValues, value: string) =>
    setValues((previous) => ({ ...previous, [field]: value }));
  const sources = accounts;
  return (
    <article
      className={`transfer-slip ${ready ? 'ready' : ''}`}
      aria-label={`Phiếu chuyển tiền phiên bản ${draft.version}`}
    >
      <div className="slip-heading">
        <span className="slip-icon">
          <Icon name="arrow" size={19} />
        </span>
        <div>
          <strong>Phiếu chuyển tiền</strong>
          <small>Bản nháp · Phiên bản {draft.version}</small>
        </div>
        <span className={`draft-badge ${ready ? 'complete' : ''}`}>
          {ready ? <Icon name="check" size={12} /> : <Icon name="clock" size={12} />}
          {ready ? 'Đủ thông tin' : 'Chờ bổ sung'}
        </span>
      </div>
      <div className={`slip-amount ${stateClass('amount')}`}>
        <span>Số tiền chuyển</span>
        <strong className={draft.amount === null ? 'missing-value' : ''}>
          {draft.amount === null ? 'Chưa có số tiền' : money(draft.amount)}
        </strong>
        {source('amount')}
      </div>
      <dl className="slip-details">
        <div className={stateClass('beneficiary_name')}>
          <dt>Người nhận</dt>
          <dd className={!draft.beneficiary_name ? 'missing-value' : ''}>
            {draft.beneficiary_name || 'Chờ xác định'}
            {source('beneficiary_name')}
          </dd>
        </div>
        <div className={stateClass('bank')}>
          <dt>Ngân hàng</dt>
          <dd className={!draft.target_bank ? 'missing-value' : ''}>
            {draft.target_bank?.name || 'Chưa cung cấp'}
            {source('bank')}
          </dd>
        </div>
        <div className={stateClass('account_no')}>
          <dt>Số tài khoản</dt>
          <dd className={`account-number ${!draft.target_account ? 'missing-value' : ''}`}>
            {draft.target_account || 'Chưa cung cấp'}
            {source('account_no')}
          </dd>
        </div>
        <div>
          <dt>Từ tài khoản</dt>
          <dd>
            {draft.source_account?.display || 'Chưa xác định'}
            {source('source_account')}
          </dd>
        </div>
        <div>
          <dt>Nội dung</dt>
          <dd>
            {draft.transfer_content || 'Chưa có nội dung'}
            {source('reference')}
          </dd>
        </div>
      </dl>
      {draft.missing_fields.length > 0 && (
        <div className="missing-fields">
          Cần bổ sung:{' '}
          {[...new Set(draft.missing_fields.map((field) => fieldLabels[field] || field))].join(
            ', ',
          )}
          .
        </div>
      )}
      {onSupplement && draft.editable !== false && !amountOnly && (
        <form
          className="supplement-form"
          onSubmit={(event) => {
            event.preventDefault();
            if (supplement && !disabled) onSupplement(supplement);
          }}
        >
          <strong>{ready ? 'Chỉnh sửa thông tin' : 'Bổ sung thông tin'}</strong>
          <label>
            Tài khoản nguồn
            <select
              value={values.source_account_ref}
              onChange={(event) => change('source_account_ref', event.target.value)}
              disabled={disabled}
            >
              <option value="">Chọn tài khoản nguồn</option>
              {draft.source_account &&
                !sources.some((item) => item.ref === draft.source_account?.ref) && (
                  <option value={draft.source_account.ref}>{draft.source_account.display}</option>
                )}
              {sources.map((item) => (
                <option key={item.ref} value={item.ref}>
                  {item.display} · Số dư {money(item.balance)}
                </option>
              ))}
            </select>
          </label>
          <label>
            Ngân hàng nhận
            {draft.bank_entry === 'input' || banks.length === 0 ? (
              <input
                value={values.bank_code}
                onChange={(event) => change('bank_code', event.target.value)}
                maxLength={32}
                placeholder="Mã ngân hàng, ví dụ VCB"
                disabled={disabled}
              />
            ) : (
              <select
                value={values.bank_code}
                onChange={(event) => change('bank_code', event.target.value)}
                disabled={disabled}
              >
                <option value="">Chọn ngân hàng</option>
                {draft.target_bank &&
                  !banks.some((item) => item.code === draft.target_bank?.code) && (
                    <option value={draft.target_bank.code}>{draft.target_bank.name}</option>
                  )}
                {banks.map((item) => (
                  <option key={item.code} value={item.code}>
                    {item.name}
                  </option>
                ))}
              </select>
            )}
          </label>
          <label>
            Số tài khoản người nhận
            <input
              inputMode="text"
              pattern="(?=.*[0-9])[A-Za-z0-9]{6,34}"
              maxLength={34}
              value={values.account_no}
              onChange={(event) => change('account_no', event.target.value)}
              disabled={disabled}
            />
          </label>
          <label>
            Số tiền (VND)
            <input
              inputMode="numeric"
              pattern="[0-9]+"
              value={values.amount}
              onChange={(event) => change('amount', event.target.value)}
              disabled={disabled}
            />
          </label>
          <label>
            Nội dung chuyển tiền
            <input
              maxLength={CHAT_LIMITS.REFERENCE}
              value={values.reference}
              onChange={(event) => change('reference', event.target.value)}
              disabled={disabled}
            />
          </label>
          <button type="submit" disabled={disabled || !supplement}>
            {ready ? 'Gửi thay đổi' : 'Gửi thông tin bổ sung'}
          </button>
          <small>
            Sami sẽ kiểm tra lại sau khi nhận thông tin. Số tiền là số nguyên VND lớn hơn 0; số tài
            khoản gồm 6–34 ký tự chữ/số và có ít nhất một chữ số.
          </small>
        </form>
      )}
      {ready && (
        <button type="button" className="demo-confirm" disabled>
          Chưa hỗ trợ chuyển tiền trong demo
        </button>
      )}
      <div className="slip-footer">
        <Icon name="shield" size={14} />
        <span>
          {ready
            ? 'Bạn hãy kiểm tra lại thông tin trên phiếu.'
            : 'Sami đang cùng bạn hoàn thiện thông tin.'}
          <small>Phiếu demo · Chưa thực hiện chuyển tiền</small>
        </span>
      </div>
    </article>
  );
}

export function MessageBlocks({
  blocks,
  banks,
  sourceAccounts,
  latestDraft,
  disabled,
  onAction,
}: {
  blocks: Block[];
  banks?: Bank[];
  sourceAccounts?: SourceAccountOption[];
  latestDraft?: ActiveDraft | null;
  disabled: boolean;
  onAction: (input: SendInput) => void;
}) {
  return (
    <>
      {blocks.map((block, index) => {
        switch (block.type) {
          case CHAT_BLOCK.TEXT:
            return (
              <p className="message-text" key={index}>
                {block.content}
              </p>
            );
          case CHAT_BLOCK.NOTICE:
            return (
              <div
                className={`message-notice notice-${block.level || 'info'}`}
                role={block.level === 'danger' ? 'alert' : 'status'}
                key={index}
              >
                <Icon name="help" size={16} />
                <span>{block.content}</span>
              </div>
            );
          case CHAT_BLOCK.TRANSFER:
            return (
              <TransferSlip
                key={`${block.draft.draft_id}-${block.draft.version}`}
                draft={block.draft}
                banks={banks}
                accounts={sourceAccounts}
                disabled={
                  disabled ||
                  latestDraft?.draft_id !== block.draft.draft_id ||
                  latestDraft?.version !== block.draft.version
                }
                onSupplement={onAction}
              />
            );
          case CHAT_BLOCK.TOPUP:
            return (
              <MobileTopupSlip
                key={`${block.draft.draft_id}-${block.draft.version}`}
                draft={block.draft}
                accounts={sourceAccounts}
                disabled={
                  disabled ||
                  latestDraft?.draft_id !== block.draft.draft_id ||
                  latestDraft?.version !== block.draft.version
                }
                onSupplement={onAction}
              />
            );
          case CHAT_BLOCK.QUICK_REPLIES:
            return (
              <div className="amount-suggestions" key={index}>
                {block.options.map((option) => (
                  <button
                    key={option.id}
                    disabled={disabled || option.enabled === false}
                    onClick={() =>
                      onAction({
                        type: MESSAGE_TYPE.QUICK_REPLY,
                        quick_reply_id: option.id,
                        text: option.label,
                      })
                    }
                  >
                    {option.label}
                  </button>
                ))}
              </div>
            );
          case CHAT_BLOCK.AMOUNTS: {
            const stale =
              latestDraft?.draft_id !== block.draft_id || latestDraft?.version !== block.version;
            return (
              <div className="amount-suggestions" key={index}>
                <small>Gợi ý số tiền</small>
                {block.values.map((value) => (
                  <button
                    key={value}
                    disabled={disabled || stale}
                    onClick={() =>
                      onAction(
                        amountSuggestionInput(
                          block,
                          value,
                          blocks.some((b) => b.type === CHAT_BLOCK.TOPUP),
                        ),
                      )
                    }
                  >
                    {money(value)}
                  </button>
                ))}
              </div>
            );
          }
          case CHAT_BLOCK.OPTIONS: {
            const stale =
              latestDraft?.draft_id !== block.draft_id || latestDraft.version !== block.version;
            return (
              <div className="option-list" key={index}>
                {block.options.map((option) => (
                  <button
                    disabled={disabled || stale}
                    key={option.ref}
                    onClick={() =>
                      onAction({
                        type: MESSAGE_TYPE.ACTION,
                        text: `Chọn ${option.label}`,
                        action: {
                          draft_id: block.draft_id,
                          version: block.version,
                          option_ref: option.ref,
                        },
                      })
                    }
                  >
                    <span className="option-avatar">{option.label.charAt(0)}</span>
                    <span>
                      <strong>{option.label}</strong>
                      <small>{option.detail}</small>
                    </span>
                    <Icon name="chevron" size={17} />
                  </button>
                ))}
                {stale && (
                  <small className="expired-options">Lựa chọn này thuộc phiên bản cũ.</small>
                )}
              </div>
            );
          }
          default:
            return null;
        }
      })}
    </>
  );
}

function Message({
  item,
  banks,
  sourceAccounts,
  latestDraft,
  disabled,
  onAction,
}: {
  item: ChatMessage;
  banks?: Bank[];
  sourceAccounts?: SourceAccountOption[];
  latestDraft?: ActiveDraft | null;
  disabled: boolean;
  onAction: (input: SendInput) => void;
}) {
  const user = item.role === MESSAGE_ROLE.USER;
  return (
    <div className={`message-row ${user ? 'user-row' : 'sami-row'}`}>
      {!user && <SamiMark small />}
      <div className="message-column">
        {!user && (
          <span className="sender-label">
            Sami <span>TRỢ LÝ CỦA BẠN</span>
          </span>
        )}
        <div className={`message-bubble ${user ? 'user-bubble' : ''}`}>
          {item.local_image && (
            <img
              className="message-image"
              src={item.local_image}
              alt="Ảnh bạn đã gửi trong phiên này"
            />
          )}
          {!item.local_image && item.attachment && (
            <span className="attachment-marker">
              <Icon name="image" size={16} />
              Ảnh đính kèm · Không lưu bản xem trước
            </span>
          )}
          {user ? (
            <p className="message-text">
              {item.text || (!item.attachment ? 'Đã chọn người nhận' : '')}
            </p>
          ) : (
            <MessageBlocks
              blocks={item.blocks || []}
              banks={banks}
              sourceAccounts={sourceAccounts}
              latestDraft={latestDraft}
              disabled={disabled}
              onAction={onAction}
            />
          )}
        </div>
        <span className="message-time">
          {time(item.created_at)}
          {user && (
            <>
              {item.delivery === 'sending' ? (
                ' · Đang gửi'
              ) : item.delivery === 'waiting' ? (
                ' · Đang xử lý'
              ) : item.delivery === 'failed' ? (
                ' · Chưa nhận kết quả'
              ) : (
                <Icon name="check" size={12} />
              )}
            </>
          )}
        </span>
      </div>
    </div>
  );
}

export function ChatPanel({
  controller,
  state,
  banks,
  sourceAccounts,
}: {
  controller: ChatController;
  state: ChatState;
  banks?: Bank[];
  sourceAccounts?: SourceAccountOption[];
}) {
  const [text, setText] = useState('');
  const [attachment, setAttachment] = useState<{
    dataUrl: string;
    name: string;
    mediaType: 'image/png' | 'image/jpeg';
  } | null>(null);
  const [attachmentError, setAttachmentError] = useState<string | null>(null);
  const [preparingImage, setPreparingImage] = useState(false);
  const list = useRef<HTMLDivElement>(null);
  const input = useRef<HTMLTextAreaElement>(null);
  const fileInput = useRef<HTMLInputElement>(null);
  const atBottom = useRef(true);
  const scrollAnchor = useRef<{ height: number; top: number } | null>(null);
  const imageGeneration = useRef(0);
  const lastMessage = useRef<string | null>(null);
  const available = state.status === 'ready' && !state.pending;
  const latestDraft = activeDraft(state.messages);
  const textLimit = Math.min(CHAT_LIMITS.TEXT, state.config.text_limit);
  const imageLimit = state.config.image_limit_bytes;
  const imageAvailable = available && state.config.image_enabled;
  const imageLimitLabel = `${Number((imageLimit / (1024 * 1024)).toFixed(2))} MiB`;

  useEffect(() => {
    input.current?.focus();
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') void controller.close();
    };
    document.addEventListener('keydown', onKey);
    return () => {
      imageGeneration.current++;
      document.removeEventListener('keydown', onKey);
    };
  }, [controller]);

  useLayoutEffect(() => {
    const element = list.current;
    if (!element) return;
    if (scrollAnchor.current) {
      if (!state.loadingHistory) {
        const anchor = scrollAnchor.current;
        element.scrollTop = anchor.top + element.scrollHeight - anchor.height;
        scrollAnchor.current = null;
      }
    } else if (atBottom.current && state.messages.at(-1)?.message_id !== lastMessage.current) {
      const newest = state.messages.at(-1);
      const row = element.querySelector('.messages-flow')?.lastElementChild;
      if (newest?.role === MESSAGE_ROLE.SAMI && row) {
        // A draft/form can be taller than the viewport. Keep Sami's opening question visible.
        const start =
          element.scrollTop + row.getBoundingClientRect().top - element.getBoundingClientRect().top;
        element.scrollTop = Math.min(
          Math.max(0, element.scrollHeight - element.clientHeight),
          Math.max(0, start - 12),
        );
      } else element.scrollTop = element.scrollHeight;
    }
    lastMessage.current = state.messages.at(-1)?.message_id || null;
  }, [state.messages, state.loadingHistory]);

  async function loadOlder() {
    if (state.loadingHistory || !state.hasMore || scrollAnchor.current || !list.current) return;
    scrollAnchor.current = { height: list.current.scrollHeight, top: list.current.scrollTop };
    await controller.loadHistory();
  }

  async function chooseFile(file: File) {
    if (!imageAvailable) return;
    const generation = ++imageGeneration.current;
    const chatId = state.chatId;
    setAttachmentError(null);
    if (file.type !== 'image/png' && file.type !== 'image/jpeg') {
      setPreparingImage(false);
      setAttachmentError('Chọn ảnh PNG hoặc JPEG.');
      return;
    }
    if (file.size > imageLimit) {
      setPreparingImage(false);
      setAttachmentError(`Ảnh cần nhỏ hơn hoặc bằng ${imageLimitLabel}.`);
      return;
    }
    setPreparingImage(true);
    try {
      const dataUrl = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result));
        reader.onerror = () => reject(new Error('read failed'));
        reader.readAsDataURL(file);
      });
      if (
        generation === imageGeneration.current &&
        controller.getSnapshot().chatId === chatId &&
        controller.getSnapshot().open
      )
        setAttachment({
          dataUrl,
          name: file.name,
          mediaType: file.type as 'image/png' | 'image/jpeg',
        });
    } catch {
      if (generation === imageGeneration.current)
        setAttachmentError('Chưa đọc được ảnh. Bạn vui lòng chọn lại.');
    } finally {
      if (generation === imageGeneration.current) setPreparingImage(false);
    }
  }

  async function chooseFixture(name: 'vietqr-amount' | 'vietqr-no-amount') {
    if (!imageAvailable) return;
    const generation = ++imageGeneration.current;
    const chatId = state.chatId;
    setAttachmentError(null);
    setPreparingImage(true);
    try {
      const result = await fetch(`/fixtures/${name}.png`);
      if (!result.ok) throw new Error('fixture unavailable');
      const blob = await result.blob();
      if (
        generation !== imageGeneration.current ||
        !controller.getSnapshot().open ||
        controller.getSnapshot().chatId !== chatId
      )
        return;
      await chooseFile(new File([blob], `${name}.png`, { type: 'image/png' }));
    } catch {
      if (generation === imageGeneration.current)
        setAttachmentError('Chưa tải được ảnh mẫu VietQR. Bạn có thể chọn ảnh từ máy.');
    } finally {
      if (generation === imageGeneration.current) setPreparingImage(false);
    }
  }

  function send(event?: FormEvent) {
    event?.preventDefault();
    if (
      !available ||
      preparingImage ||
      text.length > textLimit ||
      (attachment && !state.config.image_enabled) ||
      (!text.trim() && !attachment)
    )
      return;
    const payload: SendInput = attachment
      ? {
          type: MESSAGE_TYPE.IMAGE,
          ...(text.trim() ? { text: text.trim() } : {}),
          image: {
            media_type: attachment.mediaType,
            data_base64: attachment.dataUrl.substring(attachment.dataUrl.indexOf(',') + 1),
          },
        }
      : { type: MESSAGE_TYPE.TEXT, text: text.trim() };
    atBottom.current = true;
    void controller.send(payload, attachment?.dataUrl);
    setText('');
    setAttachment(null);
    setAttachmentError(null);
    input.current?.focus();
  }

  function action(payload: SendInput) {
    if (available) {
      atBottom.current = true;
      void controller.send(payload);
    }
  }

  return (
    <section className="chat-panel" role="dialog" aria-label="Trò chuyện với trợ lý Sami">
      <header className="chat-header">
        <SamiMark />
        <div>
          <h2>
            Sami <span>CHATPAY</span>
          </h2>
          <p>
            <i />
            Sẵn sàng giúp bạn
          </p>
        </div>
        <button
          className="close-chat"
          onClick={() => void controller.close()}
          aria-label="Kết thúc và đóng phiên Sami"
          title="Kết thúc phiên"
        >
          <Icon name="close" size={21} />
        </button>
      </header>
      <div className="chat-security">
        <Icon name="shield" size={14} />
        <span>Không gian trò chuyện riêng của bạn</span>
        <span className="chat-demo-badge">DEMO</span>
      </div>

      <div
        className="chat-messages"
        ref={list}
        onScroll={(event) => {
          const element = event.currentTarget;
          atBottom.current = element.scrollHeight - element.scrollTop - element.clientHeight < 80;
          if (element.scrollTop < 36 && element.scrollHeight > element.clientHeight + 40)
            void loadOlder();
        }}
      >
        <div className="conversation-date">
          <span>Hôm nay</span>
        </div>
        {state.status === 'opening' && (
          <div className="opening-state" role="status">
            <span className="loader" />
            <strong>Đang mở cuộc trò chuyện...</strong>
            <p>Sami sẽ có mặt ngay.</p>
          </div>
        )}
        {state.status === 'ready' && (
          <div className="history-control">
            {state.hasMore ? (
              <button onClick={() => void loadOlder()} disabled={state.loadingHistory}>
                <Icon name="clock" size={13} />
                {state.loadingHistory ? 'Đang tải...' : 'Tải tin cũ · 2 tin/lần'}
              </button>
            ) : (
              <span>Bắt đầu cuộc trò chuyện</span>
            )}
          </div>
        )}
        <div className="messages-flow" role="log" aria-live="polite" aria-relevant="additions text">
          {state.messages.map((item) => (
            <Message
              key={item.message_id}
              item={item}
              banks={banks}
              sourceAccounts={sourceAccounts}
              latestDraft={latestDraft}
              disabled={!available}
              onAction={action}
            />
          ))}
        </div>
        {state.pending?.status === 'sending' && (
          <div className="typing-state" role="status">
            <SamiMark small />
            <span>
              <i />
              <i />
              <i />
            </span>
            <small>Sami đang chuẩn bị thông tin</small>
          </div>
        )}
        {state.pending && state.pending.status !== 'sending' && (
          <div
            className={`retry-card ${state.pending.status === 'waiting' ? 'waiting' : ''}`}
            role="status"
          >
            <Icon name={state.pending.status === 'waiting' ? 'clock' : 'refresh'} size={18} />
            <div>
              <strong>
                {state.pending.status === 'waiting'
                  ? 'Sami vẫn đang xử lý lượt này'
                  : 'Chưa nhận được kết quả'}
              </strong>
              <p>
                {state.pending.status === 'waiting'
                  ? 'Bạn có thể kiểm tra lại sau vài giây. Tin nhắn sẽ không bị gửi trùng.'
                  : state.pending.error}
              </p>
              <button onClick={() => void controller.retry()}>
                {state.pending.status === 'waiting' ? 'Kiểm tra lại' : 'Thử lại cùng tin nhắn'}
                <Icon name="refresh" size={13} />
              </button>
            </div>
          </div>
        )}
        {state.error && (
          <div className="chat-error" role="alert">
            {state.error}
            {state.status === 'error' && (
              <button onClick={() => void controller.open()}>
                Kết nối lại
                <Icon name="refresh" size={14} />
              </button>
            )}
          </div>
        )}
        {state.status === 'ready' && state.messages.length < 4 && (
          <div className="starter-guide">
            <span>Bạn có thể thử</span>
            <button
              disabled={!available}
              onClick={() => action({ type: MESSAGE_TYPE.TEXT, text: 'Chuyển mẹ tiền chợ' })}
            >
              Chuyển mẹ tiền chợ <Icon name="arrow" size={14} />
            </button>
            <button
              disabled={!available}
              onClick={() => action({ type: MESSAGE_TYPE.TEXT, text: 'Nạp tiền điện thoại' })}
            >
              Nạp điện thoại <Icon name="arrow" size={14} />
            </button>
          </div>
        )}
      </div>

      <div className="composer-area">
        <div className="sample-bar">
          <span>
            <Icon name="qr" size={13} />
            VietQR mẫu
          </span>
          <button
            disabled={!imageAvailable || preparingImage}
            onClick={() => void chooseFixture('vietqr-amount')}
          >
            Có số tiền
          </button>
          <button
            disabled={!imageAvailable || preparingImage}
            onClick={() => void chooseFixture('vietqr-no-amount')}
          >
            Chưa có số tiền
          </button>
        </div>
        {attachment && (
          <div className="attachment-preview">
            <img src={attachment.dataUrl} alt="Ảnh chuẩn bị gửi" />
            <span>
              <strong>{attachment.name}</strong>
              <small>Chỉ hiển thị trong phiên hiện tại</small>
            </span>
            <button
              onClick={() => {
                imageGeneration.current++;
                setPreparingImage(false);
                setAttachment(null);
              }}
              aria-label="Bỏ ảnh đã chọn"
            >
              <Icon name="close" size={16} />
            </button>
          </div>
        )}
        {attachmentError && (
          <p className="attachment-error" role="alert">
            {attachmentError}
          </p>
        )}
        {preparingImage && (
          <p className="preparing-image" role="status">
            Đang chuẩn bị ảnh...
          </p>
        )}
        <form className="composer" onSubmit={send}>
          <textarea
            ref={input}
            aria-label="Tin nhắn cho Sami"
            placeholder={
              state.pending
                ? 'Đợi Sami xử lý lượt hiện tại...'
                : attachment
                  ? 'Thêm lời nhắn cho ảnh (không bắt buộc)'
                  : 'Nhắn cho Sami, ví dụ “chuyển mẹ 500k”'
            }
            value={text}
            maxLength={textLimit}
            rows={2}
            disabled={state.status !== 'ready' || !!state.pending}
            onChange={(event) => setText(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
                event.preventDefault();
                send();
              }
            }}
          />
          <div className="composer-bottom">
            <input
              ref={fileInput}
              type="file"
              accept="image/png,image/jpeg"
              hidden
              onChange={(event) => {
                const file = event.target.files?.[0];
                if (file) void chooseFile(file);
                event.target.value = '';
              }}
            />
            <button
              type="button"
              className="attach-button"
              onClick={() => fileInput.current?.click()}
              disabled={!imageAvailable || preparingImage}
              aria-label={`Đính kèm ảnh PNG hoặc JPEG, tối đa ${imageLimitLabel}`}
              title={`PNG / JPEG · Tối đa ${imageLimitLabel}`}
            >
              <Icon name="image" size={21} />
              <span>Gửi ảnh</span>
            </button>
            <span className="enter-hint">Enter để gửi</span>
            <button
              className="send-button"
              type="submit"
              disabled={!available || preparingImage || (!text.trim() && !attachment)}
              aria-label="Gửi tin nhắn"
            >
              <Icon name="send" size={19} />
            </button>
          </div>
        </form>
        <p className="composer-footnote">
          <Icon name="shield" size={11} />
          Sami hỗ trợ chuẩn bị phiếu. Chưa thực hiện giao dịch thật.
        </p>
      </div>
    </section>
  );
}
