import { CHAT_LIMITS, MESSAGE_ROLE, MESSAGE_TYPE } from './constants';
import { useEffect, useLayoutEffect, useRef, useState, type FormEvent } from 'react';
import type { ChatController, ChatState } from './chat-state';
import { Icon, SamiMark } from './icons';
import { DraftRequirements } from './DraftRequirements';
import { DraftChoices } from './DraftChoices';
import { SamiText } from './SamiText';
import { SamiBackground } from './SamiBackground';
import { canConfirm } from './business-flow';
import { useSpeechInput } from './useSpeechInput';
import type { ChatMessage, SendInput, EditDraftInput, SourceAccountOption } from './types';
import { activeDraft } from './response-model';

const time = (date: string) =>
  new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit' }).format(new Date(date));

export function Message({
  item,
  disabled,
  onContinue,
  onSelect,
}: {
  item: ChatMessage;
  disabled: boolean;
  onContinue?: () => void;
  onSelect?: (input: EditDraftInput) => void;
}) {
  const user = item.role === MESSAGE_ROLE.USER;
  return (
    <div className={`message-row ${user ? 'user-row' : 'sami-row'}`}>
      {!user && <SamiMark small />}
      <div className="message-column">
        {!user && (
          <span className="sender-label">
            {item.role === MESSAGE_ROLE.TOPUP_SYSTEM ? 'Hệ thống nạp điện thoại' : item.role === MESSAGE_ROLE.TRANSFER_SYSTEM ? 'Hệ thống chuyển tiền' : <>Sami <span>TRỢ LÝ CỦA BẠN</span></>}
          </span>
        )}
        <div className={`message-bubble ${user ? 'user-bubble' : ''}`}>
          {item.localImage && (
            <img
              className="message-image"
              src={item.localImage}
              alt="Ảnh bạn đã gửi trong phiên này"
            />
          )}
          {!item.localImage && item.attachment && (
            <span className="attachment-marker">
              <Icon name="image" size={16} />
              Ảnh đính kèm · Không lưu bản xem trước
            </span>
          )}
          {item.text && (user ? <p className="message-text">{item.text}</p> : <SamiText text={item.text} />)}
          {!user && item.draft && <DraftRequirements draft={item.draft} />}
          {!user && item.transaction && <div className="business-feedback" aria-label="Kết quả giao dịch">
            {item.transaction.simulated && <small>GIẢ LẬP UI · Chưa thực hiện giao dịch thật</small>}
            <strong>{item.transaction.status === 'SUCCEEDED' ? 'Giao dịch thành công' : 'Giao dịch không thành công'}</strong>
            <p>{new Intl.NumberFormat('vi-VN').format(item.transaction.amount)} VND</p>
            <small>Mã giao dịch: {item.transaction.transactionId}</small>
          </div>}
          {!user && item.draft && !disabled && <DraftChoices draft={item.draft} disabled={false} onSelect={onSelect} />}
          {!user && item.draft?.taskType === 'mobile.topup' && !disabled && canConfirm(item.draft) && onContinue && (
            <button type="button" className="continue-business" onClick={onContinue}>
              Tiếp tục xác nhận nạp điện thoại
            </button>
          )}
        </div>
        <span className="message-time">
          {time(item.createdAt)}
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
}: {
  controller: ChatController;
  state: ChatState;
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
  const speech = useSpeechInput(available, setText, (transcript) => send(undefined, transcript));
  const latestDraft = activeDraft(state.messages);
  const latestSamiId = state.messages
    .filter((item) => item.role !== MESSAGE_ROLE.USER)
    .at(-1)?.messageId;
  const textLimit = Math.min(CHAT_LIMITS.TEXT, state.config.textLimit);
  const imageLimit = state.config.imageLimitBytes;
  const imageAvailable = available && state.config.imageEnabled;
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
    } else if (atBottom.current && state.messages.at(-1)?.messageId !== lastMessage.current) {
      const newest = state.messages.at(-1);
      const row = element.querySelector('.messages-flow')?.lastElementChild;
      if (newest && newest.role !== MESSAGE_ROLE.USER && row) {
        // A draft/form can be taller than the viewport. Keep Sami's opening question visible.
        const start =
          element.scrollTop + row.getBoundingClientRect().top - element.getBoundingClientRect().top;
        element.scrollTop = Math.min(
          Math.max(0, element.scrollHeight - element.clientHeight),
          Math.max(0, start - 12),
        );
      } else element.scrollTop = element.scrollHeight;
    }
    lastMessage.current = state.messages.at(-1)?.messageId || null;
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
        setAttachmentError('Chưa tải được ảnh mẫu. Bạn có thể chọn ảnh từ máy.');
    } finally {
      if (generation === imageGeneration.current) setPreparingImage(false);
    }
  }

  function action(payload: SendInput) {
    if (available) {
      atBottom.current = true;
      void controller.send(payload);
    }
  }

  async function selectChoice(payload: EditDraftInput) {
    if (!available || speech.active || preparingImage) return;
    atBottom.current = true;
    await controller.editDraft(payload);
  }

  function send(event?: FormEvent, recognizedText?: string) {
    event?.preventDefault();
    const outgoingText = recognizedText ?? text;
    if (
      !available ||
      (speech.active && recognizedText === undefined) ||
      preparingImage ||
      outgoingText.length > textLimit ||
      (attachment && !state.config.imageEnabled) ||
      (!outgoingText.trim() && !attachment)
    )
      return;
    const payload: SendInput = attachment
      ? {
          type: MESSAGE_TYPE.IMAGE,
          ...(outgoingText.trim() ? { text: outgoingText.trim() } : {}),
          image: {
            mediaType: attachment.mediaType,
            dataBase64: attachment.dataUrl.substring(attachment.dataUrl.indexOf(',') + 1),
          },
        }
      : { type: MESSAGE_TYPE.TEXT, text: outgoingText.trim() };
    atBottom.current = true;
    void controller.send(payload, attachment?.dataUrl);
    setText('');
    setAttachment(null);
    setAttachmentError(null);
    input.current?.focus();
  }


  return (
    <section className="chat-panel" role="dialog" aria-label="Trò chuyện với trợ lý Sami">
      <SamiBackground />
      <header className="chat-header">
        <button
          className="close-chat"
          onClick={() => void controller.close()}
          aria-label="Kết thúc và đóng phiên Sami"
          title="Kết thúc phiên"
        >
          <img src="/assets/figma-sami/back.svg" alt="" />
        </button>
        <div className="sami-design-title">
          <span className="sami-design-orb">
            <img src="/assets/figma-sami/sami-orb.png" alt="" />
          </span>
          <h2>Sami</h2>
        </div>
        <button
          type="button"
          className="draft-shortcut"
          aria-label={latestDraft?.taskType === 'transfer.domestic' ? 'Mở màn chuyển tiền' : 'Xem phiếu hiện tại'}
          disabled={latestDraft?.taskType === 'transfer.domestic' && (!available || !canConfirm(latestDraft))}
          onClick={() => {
            if (latestDraft?.taskType === 'transfer.domestic') {
              controller.openConfirmation();
              return;
            }
            const cards = list.current?.querySelectorAll('.transfer-slip');
            if (cards?.length)
              cards[cards.length - 1].scrollIntoView({ block: 'start', behavior: 'smooth' });
            else input.current?.focus();
          }}
        >
          <img src="/assets/figma-sami/transfer.svg" alt="" />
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
              key={item.messageId}
              item={item}
              disabled={
                !available || (item.role !== MESSAGE_ROLE.USER && item.messageId !== latestSamiId)
              }
              onContinue={controller.openConfirmation}
              onSelect={selectChoice}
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
              <small>SAMI đang suy nghĩ...</small>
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
        {state.status === 'ready' &&
          !state.messages.some((item) => item.role === MESSAGE_ROLE.USER) && (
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
        <details className="sample-tools">
          <summary>Ảnh mẫu demo</summary>
          <div className="sample-bar">
            <span>
              <Icon name="qr" size={13} />
              Ảnh mẫu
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
        </details>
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
              type="button"
            >
              <Icon name="close" size={16} />
            </button>
          </div>
        )}

          <textarea
            ref={input}
            aria-label="Tin nhắn cho Sami"
            placeholder={
              state.pending
                ? 'Đợi Sami xử lý lượt hiện tại...'
                : attachment
                  ? 'Thêm lời nhắn cho ảnh (không bắt buộc)'
                  : 'Hãy hỏi SAMI nhé'
            }
            value={text}
            maxLength={textLimit}
            rows={2}
            disabled={state.status !== 'ready' || !!state.pending || speech.active}
            onChange={(event) => setText(event.target.value)}
            onPaste={(event) => {
              const image = Array.from(event.clipboardData.items)
                .find(item => item.kind === 'file' && item.type.startsWith('image/'))
                ?.getAsFile();
              if (!image) return;
              event.preventDefault();
              if (imageAvailable && !speech.active) void chooseFile(image);
            }}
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
              <img src="/assets/figma-sami/plus.svg" alt="" />
            </button>
            <span className="enter-hint">Enter để gửi</span>
            <button
              type="button"
              className={`voice-button ${speech.active ? 'listening' : ''}`}
              aria-label={speech.active ? 'Kết thúc và gửi giọng nói' : 'Nhập bằng giọng nói'}
              aria-pressed={speech.active}
              disabled={!available || preparingImage}
              onClick={() => (speech.active ? speech.stop() : speech.start(text, textLimit))}
            >
              {speech.active ? (
                <span className="voice-stop" />
              ) : (
                <img src="/assets/figma-sami/mic.svg" alt="" />
              )}
            </button>
            <button
              className="send-button"
              type="submit"
              disabled={
                !available ||
                speech.active ||
                preparingImage ||
                text.length > textLimit ||
                (!text.trim() && !attachment)
              }
              aria-label="Gửi tin nhắn"
              title={
                text.trim() || attachment ? 'Gửi tin nhắn' : 'Nhập tin nhắn hoặc chọn ảnh để gửi'
              }
            >
              <Icon name="send" size={19} />
            </button>
          </div>
        </form>
        <p className={`voice-guidance ${speech.active ? 'active' : ''}`} role="status">
          {speech.active
            ? 'Đang nghe… Tin nhắn sẽ tự gửi khi bạn nói xong. Bạn cũng có thể bấm dừng để gửi ngay.'
            : 'Bấm mic để nói tiếng Việt. Tin nhắn sẽ tự gửi khi nhận dạng kết thúc; bạn vẫn có thể nhập và gửi bằng bàn phím. Giọng nói có thể được xử lý qua dịch vụ của trình duyệt.'}
        </p>
        {speech.error && (
          <p className="voice-error" role="alert">
            {speech.error}
          </p>
        )}
        <p className="composer-footnote">
          <Icon name="shield" size={11} />
          Sami hỗ trợ chuẩn bị phiếu. Chưa thực hiện giao dịch thật.
        </p>
      </div>
    </section>
  );
}
