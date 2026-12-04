# Kết nối BankInfo và Bene

Chat có hai HTTP client riêng cho tài khoản nguồn và người thụ hưởng. Bản này
chạy bằng **contract banking mock hiện có**, chưa phải contract API thật.

```text
ConversationOrchestrator → TransferProcessor / MobileTopupProcessor
                              ↓ BankingData
                         Fixtures (local/demo)
                          ├─ BankInfoClient → tài khoản nguồn, số dư
                          ├─ BeneClient     → người thụ hưởng đã lưu
                          └─ BankingClient → directory, tra tên, cấu hình nạp
```

`BankingData` là interface dữ liệu nghiệp vụ mà processor cần. `Fixtures` là
adapter local/demo, không còn xuất hiện trong processor hoặc bước kiểm dữ liệu
AI. Khi tích hợp hệ thống thật, có thể thay adapter mà không đổi API FE, form
hoặc schema DB. Không cần thêm bảng chỉ để gọi hai service ngoài.

## Contract đang chạy

| Client | Request mock | DTO ngoài → dữ liệu Chat |
| --- | --- | --- |
| `BankInfoClient` | `GET /mock/banking/v1/accounts?customer_id=...` | `AccountResponse(ref,display,availableBalance)` → `SourceAccountOption(ref,display,balance)` |
| `BeneClient` | `GET /mock/banking/v1/beneficiaries?customer_id=...` | `BeneficiaryResponse(displayName,bankCode,accountNo,name)` → `Beneficiary(alias,Recipient)` |

Response ngoài có envelope `{ "data": [...] }`. Các record response và bước
đọc/kiểm kiểu/mapping nằm trong từng client. `BankingHttp` chỉ phụ trách HTTP,
timeout, kiểm status/envelope; không chứa quy tắc chuyển tiền hoặc nạp điện thoại.
STK là chuỗi để giữ số 0 đầu. Số dư phải là số nguyên không âm trong miền long;
không chuyển chuỗi tiền, số thập phân hoặc dữ liệu thiếu thành 0.

`displayName` được dùng làm biệt danh để khớp câu chat; Chat cũng nhận diện
chính xác tên chính thức đầy đủ trong c âu, không dò gần đúng theo một phần tên.
Biệt danh trùng không được tự chọn người nhận. Tên lưu trong Bene chỉ là thông
tin danh bạ; khi dựng phiếu, Chat vẫn tra tên chính thức bằng Name Inquiry theo
cặp ngân hàng + STK. API này và Bank Directory giữ ở adapter mock cũ cho tới
khi có contract xác nhận chúng thuộc service nào.

## Cấu hình YAML

Trong `sacompay-chat-service/src/main/resources/application.yml`:

| Thuộc tính | Biến môi trường | Mặc định demo |
| --- | --- | --- |
| `chat.bank-info.base-url` | `BANK_INFO_BASE_URL` | `BANKING_BASE_URL`, hoặc rỗng |
| `chat.bank-info.key` | `BANK_INFO_KEY` | `BANKING_MOCK_KEY`, hoặc key giả demo |
| `chat.bank-info.timeout-ms` | `BANK_INFO_TIMEOUT_MS` | `BANKING_TIMEOUT_MS`, hoặc 2000 |
| `chat.bene.base-url` | `BENE_BASE_URL` | `BANKING_BASE_URL`, hoặc rỗng |
| `chat.bene.key` | `BENE_KEY` | `BANKING_MOCK_KEY`, hoặc key giả demo |
| `chat.bene.timeout-ms` | `BENE_TIMEOUT_MS` | `BANKING_TIMEOUT_MS`, hoặc 2000 |

Hai URL/key/timeout có thể đặt độc lập. Header đang dùng là `X-Internal-Key`
theo contract mock. Client không gửi key AI hay tự forward JWT của FE.
`BANKING_BASE_URL` vẫn điều khiển directory, name inquiry và cấu hình nạp.

Chạy bằng `scripts/start-banking-demo.ps1` như trước: cả hai client tự dùng
`BANKING_BASE_URL=http://127.0.0.1:8092`. Nếu chạy main bằng IntelliJ và muốn
gọi HTTP mock, khởi động `node banking-mock/server.mjs`, đặt `BANKING_BASE_URL`
trong Run Configuration. Nếu không cấu hình URL, adapter local/demo vẫn dùng
snapshot fixture để giữ đường chạy local cũ.

Không fallback khi URL đã được cấu hình nhưng upstream lỗi. Danh sách rỗng
hợp lệ khác timeout/401/5xx hoặc JSON sai. Lỗi xử lý lượt giữ nguyên phiếu trước
đó và trả tin nhắn lỗi; cùng client ID replay phản hồi đã lưu theo flow hiện tại.

## Quyền sở hữu và số dư

- Owner lấy từ ngữ cảnh xác thực của Chat; FE không được chọn customer ID của
  request banking. Mock dùng owner demo trực tiếp làm `customer_id`.
- Mỗi lượt xử lý phiếu tải lại tài khoản nguồn. Chỉ dùng ref có trong danh sách
  của khách; số dư/display lấy từ response mới, không lấy từ FE/phiếu cũ.
- Nếu nguồn bị xóa hoặc không còn được trả về sau bước kiểm form, phiếu thiếu
  nguồn tiền và chưa được xác nhận; không dereference null.
- HTTP nằm ngoài transaction DB. Không cache số dư hoặc danh bạ theo biến toàn
  cục; không gửi tài khoản nguồn, số dư hay toàn bộ danh bạ sang AI.
- Bản demo không thực thi tiền. Khi nối nghiệp vụ thật, phải xác thực lại và
  kiểm số dư/hạn mức tại thời điểm xác nhận giao dịch.

## Khi có API thật

Cần curl/OpenAPI cho method/path, envelope, phân trang, mã lỗi, xác thực và
mapping khách đã đăng nhập sang customer ID. Cần biết tiền tệ, trạng thái được
phép ghi nợ, ý nghĩa số dư và service cung cấp tra tên/directory. Sau đó cập nhật
DTO/mapper/auth của từng client và adapter `BankingData`; không chỉ đổi URL
nếu response thực tế khác mock. Không dùng token demo cho production.

Postman mock hiện có tiếp tục dùng được vì endpoint không đổi; xem
[collection và cách chạy](banking-mock.md).
