import { useEffect, useState } from 'react';
import { directorySearch, loadDemoCatalog, type DemoCatalog } from './demo-directory';
import './DemoDirectory.css';

export function DemoDirectory({
  identity,
  onCatalog,
}: {
  identity: string;
  onCatalog?: (identity: string, catalog: DemoCatalog) => void;
}) {
  const [catalog, setCatalog] = useState<DemoCatalog | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [view, setView] = useState<'beneficiaries' | 'banks'>('beneficiaries');
  const [query, setQuery] = useState('');
  const [feedback, setFeedback] = useState('');
  useEffect(() => {
    const abort = new AbortController();
    setCatalog(null);
    setError(null);
    loadDemoCatalog(identity, abort.signal)
      .then((data) => {
        if (!abort.signal.aborted) {
          setCatalog(data);
          onCatalog?.(identity, data);
        }
      })
      .catch((reason) => {
        if (!abort.signal.aborted)
          setError(reason instanceof Error ? reason.message : 'Chưa tải được danh sách demo.');
      });
    return () => abort.abort();
  }, [identity, attempt, onCatalog]);
  const needle = directorySearch(query);
  const matches = (...values: string[]) => directorySearch(values.join(' ')).includes(needle);
  const beneficiaries =
    catalog?.beneficiaries.filter((item) =>
      matches(
        item.display_name,
        item.name,
        item.account_no,
        item.bank_name,
        item.bank_code,
        catalog.banks.find((bank) => bank.code === item.bank_code)?.provider_code || '',
      ),
    ) || [];
  const banks =
    catalog?.banks.filter((item) =>
      matches(item.name, item.description, item.provider_code, item.code),
    ) || [];
  function selectView(next: typeof view) {
    setView(next);
    setQuery('');
    setFeedback('');
  }
  async function copy(value: string, kind: 'account' | 'bank') {
    try {
      await navigator.clipboard.writeText(value);
      setFeedback(kind === 'account' ? 'Đã sao chép số tài khoản.' : 'Đã sao chép mã ngân hàng.');
    } catch {
      setFeedback('Chưa sao chép được. Bạn có thể chọn và sao chép thông tin trong danh sách.');
    }
  }
  return (
    <section
      id="du-lieu-demo"
      className="demo-directory"
      aria-label="Người thụ hưởng và ngân hàng demo"
    >
      <div className="directory-heading">
        <div>
          <span className="directory-eyebrow">DỮ LIỆU DEMO</span>
          <h2>Người thụ hưởng & ngân hàng</h2>
          <p>Tra cứu và sao chép thông tin để thử trò chuyện cùng Sami.</p>
        </div>
        <span className="directory-mark">Chỉ dùng thử</span>
      </div>
      {!catalog && !error && (
        <p className="directory-empty" role="status">
          Đang tải danh sách…
        </p>
      )}
      {error && (
        <div className="directory-empty" role="alert">
          <p>{error}</p>
          <button onClick={() => setAttempt((value) => value + 1)}>Tải lại danh sách</button>
        </div>
      )}
      {catalog && (
        <>
          <div className="directory-toolbar">
            <div className="directory-switch" aria-label="Chọn danh sách">
              <button
                aria-pressed={view === 'beneficiaries'}
                onClick={() => selectView('beneficiaries')}
              >
                Người thụ hưởng ({catalog.beneficiaries.length})
              </button>
              <button aria-pressed={view === 'banks'} onClick={() => selectView('banks')}>
                Ngân hàng ({catalog.banks.length})
              </button>
            </div>
            <span>
              {view === 'banks'
                ? `${catalog.banks.filter((bank) => bank.supported).length} ngân hàng hỗ trợ chuyển khoản`
                : 'Tìm bằng tên gợi nhớ, ngân hàng hoặc STK'}
            </span>
          </div>
          <label className="directory-search">
            <span>{view === 'beneficiaries' ? 'Tìm người thụ hưởng' : 'Tìm ngân hàng'}</span>
            <input
              type="search"
              aria-label="Tìm trong danh sách demo"
              value={query}
              onChange={(event) => {
                setQuery(event.target.value);
                setFeedback('');
              }}
              placeholder={
                view === 'beneficiaries'
                  ? 'Ví dụ: Mẹ, Anh Nam, 0123456789…'
                  : 'Ví dụ: Vietcombank, VCB, 970436…'
              }
            />
          </label>
          <div className="directory-feedback" role="status" aria-live="polite">
            {feedback}
          </div>
          {view === 'beneficiaries' && catalog.beneficiaries.length === 0 ? (
            <p className="directory-empty">Hồ sơ này chưa lưu người thụ hưởng.</p>
          ) : (view === 'beneficiaries' ? beneficiaries.length : banks.length) === 0 ? (
            <p className="directory-empty">Không tìm thấy kết quả phù hợp.</p>
          ) : (
            <ul
              className={`directory-list ${view === 'banks' ? 'directory-banks' : ''}`}
              aria-label={
                view === 'beneficiaries' ? 'Danh sách người thụ hưởng' : 'Danh sách ngân hàng'
              }
            >
              {view === 'beneficiaries'
                ? beneficiaries.map((item) => (
                    <li className="directory-recipient" key={item.id}>
                      <div className="directory-recipient-heading">
                        <span className="directory-avatar" aria-hidden="true">
                          {item.display_name.slice(0, 1)}
                        </span>
                        <div>
                          <h3>{item.display_name}</h3>
                          <p>{item.name}</p>
                        </div>
                      </div>
                      {catalog.beneficiaries.filter(
                        (other) =>
                          directorySearch(other.display_name) ===
                          directorySearch(item.display_name),
                      ).length > 1 && (
                        <span className="directory-duplicate">Trùng tên gợi nhớ</span>
                      )}
                      <div className="directory-account">
                        <div>
                          <span>{item.bank_name}</span>
                          <code>{item.account_no}</code>
                        </div>
                        <button
                          aria-label={`Sao chép STK của ${item.display_name} tại ${item.bank_name}`}
                          onClick={() => void copy(item.account_no, 'account')}
                        >
                          Sao chép STK
                        </button>
                      </div>
                    </li>
                  ))
                : banks.map((item) => (
                    <li
                      className={`directory-bank ${item.supported ? '' : 'directory-unsupported'}`}
                      key={item.code}
                    >
                      <div className="directory-bank-heading">
                        <span className="directory-bank-code">{item.provider_code}</span>
                        <div>
                          <h3>{item.name}</h3>
                          <p>{item.description}</p>
                        </div>
                      </div>
                      <div className="directory-bank-footer">
                        <div>
                          <span>
                            BIN <code>{item.code}</code>
                          </span>
                          <small>
                            {item.supported ? 'Hỗ trợ chuyển khoản' : 'Chưa hỗ trợ chuyển khoản'}
                          </small>
                        </div>
                        <button
                          aria-label={`Sao chép mã ${item.name}`}
                          onClick={() => void copy(item.provider_code, 'bank')}
                        >
                          Sao chép mã
                        </button>
                      </div>
                    </li>
                  ))}
            </ul>
          )}
          <p className="directory-note">
            Dữ liệu giả lập theo hồ sơ demo đang chọn. Bạn có thể sao chép STK rồi dán vào chat;
            kiểm tra tên và ngân hàng khi có tên gợi nhớ trùng nhau.
          </p>
        </>
      )}
    </section>
  );
}
