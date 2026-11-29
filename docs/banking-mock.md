# Mock API nghiệp vụ SacomPay

Từ lần tách BankInfo/Bene, tài khoản nguồn và danh bạ dùng hai client có
URL/key/timeout riêng. Mock API và collection giữ nguyên; xem
[ranh giới tích hợp và DTO](bankinfo-bene.md). `BANKING_BASE_URL` vẫn cấu hình
chung cho demo; có thể override bằng `BANK_INFO_BASE_URL` và `BENE_BASE_URL`.

Chat dùng AI hiện tại để phân tích; bốn nhóm thông tin nghiệp vụ được cung cấp bởi
HTTP mock riêng. Dữ liệu ngân hàng, người nhận và tên tài khoản lấy từ snapshot
SacomPay đang có. Tài khoản nguồn và số dư là dữ liệu giả phục vụ demo.

```text
React → Chat Service → AI Service
                    → Banking mock :8092
                       ├─ Account
                       ├─ Beneficiary
                       ├─ Bank Directory
                       └─ Name Inquiry
```

## Khởi động

Từ thư mục repo, dừng demo đang chạy rồi dùng script mới:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1
powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
```

Nếu đã build Java, thêm `-SkipBuild`. Script gọi lại `start-local.ps1` hiện có,
không thay đổi cấu hình AI của bạn. React ở `http://127.0.0.1:5173`, Chat ở cổng
8080 và banking mock ở cổng 8092. Dừng cả ba bằng `scripts/stop-local.ps1`.
Docker Compose cũng có banking mock và kết nối Chat qua mạng nội bộ.

`BANKING_BASE_URL=http://127.0.0.1:8092` bật adapter HTTP của Chat.
`BANKING_MOCK_KEY` mặc định `demo-banking-key`, chỉ là key giả dùng cho mock, tách
biệt hoàn toàn với key AI. `BANKING_TIMEOUT_MS` mặc định 2000 ms. Directory được
cache trong Chat; accounts, beneficiaries và inquiry được gọi HTTP. Khi có lỗi
HTTP/timeout, adapter báo lỗi; không fallback sang dữ liệu nội bộ. Khi không đặt
URL, constructor fixture cũ vẫn dùng được cho unit test và đường chạy local cũ.

## API và thứ tự gọi

Base URL: `http://127.0.0.1:8092/mock/banking/v1`.
Mọi API cần header `X-Internal-Key: demo-banking-key`.

| Thứ tự | Method / path | Dữ liệu |
| --- | --- | --- |
| 1 | `GET /accounts?customer_id=demo-alice` | Tài khoản nguồn, `ref`, số dư khả dụng |
| 2 | `GET /beneficiaries?customer_id=demo-alice` | Người nhận đã lưu, biệt danh và STK |
| 3 | `GET /banks` | Mã/BIN, alias và trạng thái hỗ trợ |
| 4 | `POST /name-inquiry` | Tên chính thức theo cặp ngân hàng/STK |

Inquiry body:

```json
{"bank_code":"970436","account_no":"0123456789"}
```

Kết quả: `data.name = NGUYEN VAN CUONG`; STK giữ nguyên số 0 đầu.
Bank code nhận BIN hoặc mã provider như `VCB`/`TCB`. Sai cặp ngân hàng/STK trả
404 `ACCOUNT_NOT_FOUND`, ngân hàng không hỗ trợ trả 422. STK kiểu số bị từ chối
400. Sai key trả 401. `GET /healthz` trả trạng thái server, không cần key.

Profiles: `demo-alice`/`demo-bob` có danh bạ mẫu; `demo-empty` không có người nhận;
`demo-duplicate` có hai người cùng biệt danh “Mẹ”. Accounts trả hai tài khoản nguồn
với số dư khả dụng 20 triệu và 200 triệu VND. Đây không phải dữ liệu ngân hàng thật.

## Postman và contract

Import [SAMI-Banking-Mock.postman_collection.json](../postman/SAMI-Banking-Mock.postman_collection.json),
chạy request 01 → 07. Biến `bankingUrl` và `bankingKey` đã có trong collection.
Không cần môi trường Postman riêng hoặc token Azure.

[OpenAPI](../contracts/banking-mock.openapi.json) mô tả request/response và mã lỗi.
Sinh lại bằng `node scripts/generate-banking-mock.mjs`.
Chạy test mock bằng `node --test banking-mock/test/server.test.mjs`.
