import { useCallback, useEffect, useMemo, useState, useSyncExternalStore } from 'react';
import { createApi } from './api';
import { ChatController } from './chat-state';
import { ChatPanel } from './ChatPanel';
import { BusinessConfirmation } from './BusinessConfirmation';
import { Icon, SamiMark } from './icons';
import { DemoDirectory } from './DemoDirectory';
import type { DemoCatalog } from './demo-directory';
import type { Bank, SourceAccountOption } from './types';

const identities = [
  { value: 'alice', name: 'Minh Anh', description: 'Một người nhận “mẹ”', initials: 'MA' },
  { value: 'bob', name: 'Hoàng Nam', description: 'Chủ phiên thứ hai', initials: 'HN' },
  { value: 'empty', name: 'Danh bạ trống', description: 'Chưa lưu người nhận', initials: 'DB' },
  {
    value: 'duplicate',
    name: 'Trùng biệt danh',
    description: 'Hai người nhận “mẹ”',
    initials: 'TB',
  },
];

export function App() {
  const remote = import.meta.env.VITE_CHAT_MODE === 'remote';
  const [identity, setIdentity] = useState('alice');
  const [bankCatalog, setBankCatalog] = useState<{
    identity: string;
    banks: Bank[];
    accounts: SourceAccountOption[];
  } | null>(null);
  const onCatalog = useCallback((owner: string, catalog: DemoCatalog) => {
    setBankCatalog({
      identity: owner,
      banks: catalog.banks.filter((bank) => bank.supported),
      accounts: catalog.accounts || [],
    });
  }, []);
  const banks = !remote && bankCatalog?.identity === identity ? bankCatalog.banks : [];
  const controller = useMemo(() => new ChatController(createApi(identity)), [identity]);
  const state = useSyncExternalStore(controller.subscribe, controller.getSnapshot);
  const selected = remote
    ? { name: 'API Chat từ xa', initials: 'API' }
    : identities.find((item) => item.value === identity)!;
  useEffect(
    () => () => {
      void controller.close();
    },
    [controller],
  );

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="brand" href="#" aria-label="SacomPay trang chủ">
          <span className="brand-symbol">
            S<span>›</span>
          </span>
          <span>
            Sacom<span className="brand-light">Pay</span>
            <small>NGÂN HÀNG CHO CUỘC SỐNG</small>
          </span>
        </a>
        <div className="workspace-label">KHÔNG GIAN CỦA BẠN</div>
        <nav aria-label="Điều hướng chính">
          <a href="#tong-quan" className="nav-item active">
            <Icon name="grid" />
            <span>Tổng quan</span>
            <i />
          </a>
          <a href="#tai-khoan" className="nav-item">
            <Icon name="wallet" />
            <span>Tài khoản</span>
          </a>
          <button className="nav-item" onClick={() => void controller.open()}>
            <Icon name="arrow" />
            <span>Chuyển tiền</span>
            <span className="tiny-badge">Sami</span>
          </button>
          <a href="#cung-sami" className="nav-item">
            <Icon name="sparkles" />
            <span>Khám phá Sami</span>
          </a>
          {!remote && (
            <a href="#du-lieu-demo" className="nav-item">
              <Icon name="card" />
              <span>Dữ liệu demo</span>
            </a>
          )}
        </nav>
        <div className="sidebar-bottom">
          <div className="safe-note">
            <span className="safe-icon">
              <Icon name="shield" size={22} />
            </span>
            <strong>An tâm mỗi ngày</strong>
            <p>Thông tin của bạn luôn được bảo vệ.</p>
          </div>
          <a className="support-link" href="#huong-dan">
            <Icon name="help" size={19} />
            Trợ giúp & hướng dẫn
            <Icon name="chevron" size={15} />
          </a>
          <span className="version">SacomPay · ChatPay demo 1.0</span>
        </div>
      </aside>

      <div className="workspace">
        <header className="topbar">
          <div className="breadcrumb">
            Ngân hàng số <span>/</span> <strong>Tổng quan</strong>
          </div>
          <div className="topbar-actions">
            <span className="demo-label">
              <i />
              MÔI TRƯỜNG DEMO
            </span>
            <div className="profile">
              <span className="avatar">{selected.initials}</span>
              <div>
                <strong>{selected.name}</strong>
                <small>Tài khoản trải nghiệm</small>
              </div>
            </div>
          </div>
        </header>
        <main id="tong-quan">
          <section className="page-heading">
            <div>
              <div className="eyebrow">MỘT NGÀY MỚI, NHIỀU KHẢ NĂNG</div>
              <h1>
                Chào {remote ? 'bạn' : identity === 'alice' ? 'Minh Anh' : selected.name}{' '}
                <span className="greeting-sun">✳</span>
              </h1>
              <p>Mọi điều bạn cần, gọn trong một chạm.</p>
            </div>
            <span className="date-chip">Chủ nhật, 15 tháng 11</span>
          </section>

          <div className="dashboard-grid">
            <section id="tai-khoan" className="account-section">
              <div className="section-title">
                <h2>Tài khoản của bạn</h2>
                <span className="muted-small">Dữ liệu minh họa</span>
              </div>
              <div className="account-card">
                <div className="account-top">
                  <span>
                    <Icon name="wallet" size={18} />
                    TÀI KHOẢN THANH TOÁN
                  </span>
                  <span className="card-mini-brand">SacomPay</span>
                </div>
                <span className="balance-label">Số dư khả dụng</span>
                <div className="balance">
                  28.650.000 <span>VND</span>
                </div>
                <div className="account-bottom">
                  <span>
                    •••• •••• 6789 <span className="account-type">VND</span>
                  </span>
                  <span className="card-status">
                    <i />
                    Đang hoạt động
                  </span>
                </div>
                <span className="card-orbit orbit-one" />
                <span className="card-orbit orbit-two" />
              </div>
              <div className="quick-actions">
                <button onClick={() => void controller.open()}>
                  <span className="quick-icon">
                    <Icon name="arrow" size={23} />
                  </span>
                  <strong>Chuyển tiền</strong>
                  <small>Cùng trợ lý Sami</small>
                </button>
                <button onClick={() => void controller.open()}>
                  <span className="quick-icon">
                    <Icon name="image" size={23} />
                  </span>
                  <strong>Gửi ảnh</strong>
                  <small>Từ ảnh có sẵn</small>
                </button>
                <a href="#huong-dan">
                  <span className="quick-icon">
                    <Icon name="help" size={23} />
                  </span>
                  <strong>Cách sử dụng</strong>
                  <small>Ba bước thật đơn giản</small>
                </a>
              </div>
            </section>

            <section className="sami-intro" id="cung-sami">
              <span className="intro-pill">
                <Icon name="sparkles" size={14} />
                MỘT CÁCH CHUYỂN TIỀN MỚI
              </span>
              <h2>
                Cứ nói tự nhiên.
                <br />
                <span>Để Sami giúp bạn.</span>
              </h2>
              <p>
                Nhắn người nhận, số tiền hoặc gửi ảnh có thông tin chuyển tiền. Sami chuẩn bị phiếu
                để bạn kiểm tra.
              </p>
              <button className="primary-button" onClick={() => void controller.open()}>
                Trò chuyện với Sami <Icon name="arrow" size={18} />
              </button>
              <div className="intro-mascot">
                <span className="intro-ring" />
                <SamiMark />
                <span className="mascot-star star-one">✦</span>
                <span className="mascot-star star-two">✧</span>
              </div>
              <span className="intro-footnote">
                <Icon name="shield" size={14} />
                Bạn luôn là người kiểm tra thông tin.
              </span>
            </section>

            {!remote && <DemoDirectory key={identity} identity={identity} onCatalog={onCatalog} />}
            <section className="journey-card" id="huong-dan">
              <div className="section-title">
                <h2>Chuyển tiền, nhẹ nhàng hơn</h2>
                <span className="small-outline">SAMI CHATPAY</span>
              </div>
              <div className="journey-steps">
                <div>
                  <span>01</span>
                  <strong>Bắt đầu bằng lời nhắn</strong>
                  <p>
                    Thử “Chuyển mẹ tiền chợ”, “Nạp điện thoại 50k” hoặc gửi ảnh thông tin người
                    nhận.
                  </p>
                </div>
                <div>
                  <span>02</span>
                  <strong>Bổ sung khi Sami hỏi</strong>
                  <p>Nhắn “500k”. Sami tiếp tục ngay trên phiếu đang mở.</p>
                </div>
                <div>
                  <span>03</span>
                  <strong>Xác nhận thông tin nghiệp vụ</strong>
                  <p>Đủ thông tin, Sami mở màn xác nhận demo. Bạn có thể quay lại chat để sửa.</p>
                </div>
              </div>
              <div className="demo-notice">
                <Icon name="shield" size={17} />
                <span>
                  Bản demo có màn xác nhận thông tin, chưa thực hiện giao dịch. Toàn bộ tài khoản
                  và người dùng là dữ liệu giả lập.
                </span>
              </div>
            </section>
          </div>
          <footer className="page-footer">
            <span>© 2026 SacomPay. Đồng hành cùng cuộc sống.</span>
            <span>
              An toàn <i />
              Thuận tiện <i />
              Dễ dàng
            </span>
          </footer>
        </main>
      </div>

      <div className="demo-controls">
        {remote ? (
          <span>Đang kết nối API Chat từ xa</span>
        ) : (
          <>
            <label htmlFor="demo-identity">Hồ sơ demo</label>
            <select
              id="demo-identity"
              value={identity}
              onChange={(event) => {
                void controller.close();
                setIdentity(event.target.value);
              }}
            >
              {identities.map((item) => (
                <option key={item.value} value={item.value}>
                  {item.name} · {item.description}
                </option>
              ))}
            </select>
          </>
        )}
      </div>
      {!state.open && state.error && (
        <div className="closed-error" role="status">
          {state.error}
        </div>
      )}
      {!state.open && (
        <button
          className="chat-launcher"
          onClick={() => void controller.open()}
          aria-label="Mở trợ lý Sami"
        >
          <SamiMark small />
          <span>
            <strong>Sami ở đây</strong>
            <small>Cần chuyển tiền? Cứ nhắn nhé.</small>
          </span>
          <Icon name="chat" size={21} />
        </button>
      )}
      {state.open && state.confirmation && (
        <BusinessConfirmation
          key={`${state.confirmation.draftId}:${state.confirmation.version}`}
          draft={state.confirmation}
          banks={banks}
          accounts={!remote && bankCatalog?.identity === identity ? bankCatalog.accounts : []}
          disabled={!!state.pending || state.simulating}
          processing={state.simulating}
          onConfirm={() => void controller.simulateTransaction()}
          feedback={
            state.pending
              ? state.pending.status === 'sending'
                ? 'Sami đang kiểm tra thay đổi...'
                : state.pending.error || 'Sami vẫn đang xử lý. Bạn có thể kiểm tra lại.'
              : state.error || (state.confirmation.status === 'PENDING_INPUT'
                ? state.messages.filter((message) => message.role === 'SAMI').at(-1)?.text
                : undefined)
          }
          onRetry={state.pending && state.pending.status !== 'sending' ? () => void controller.retry() : undefined}
          onBack={controller.returnToChat}
          onEdit={(input) => void controller.editDraft(input)}
        />
      )}
      {state.open && !state.confirmation && (
        <ChatPanel
          key={`${identity}-${state.chatId || 'opening'}`}
          controller={controller}
          state={state}
          sourceAccounts={!remote && bankCatalog?.identity === identity ? bankCatalog.accounts : []}
        />
      )}
    </div>
  );
}
