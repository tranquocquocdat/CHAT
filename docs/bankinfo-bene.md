# Tích hợp account và bene qua client

Cập nhật 07/12/2026: processor nhận DTO trực tiếp từ các client; không đi qua facade BankingData cho account/bene.

```text
TransferProcessor → BankInfoClient.accounts(customerId)
                  → BeneClient.beneficiaries(customerId)
                  → BankingData (directory, name inquiry, policy)
TopupProcessor    → BankInfoClient.accounts(customerId)
                  → BankingData (provider, catalog, limits)
```

## Cấu trúc

- `src/main/.../client/banking/BankInfoClient`: truy cập danh sách nguồn tiền và số dư.
- `src/main/.../client/banking/BeneClient`: truy cập người thụ hưởng đã lưu.
- `src/main/.../client/banking/BankingData`: các khả năng banking còn lại; đã bỏ các hàm account/bene trùng.
- `src/main/.../client/banking/response/`: BankInfo, FundingAccount, FundingAccountOption, Beneficiary, Recipient, MobileProvider, TopupCatalog, TopupLimits.
- `src/test/.../client/banking/mock/`: Fixtures, SacompayCatalog, FixturePhoneProviders, TestTopupCatalog.
- HTTP mock và DTO wire riêng của HTTP mock cũng chỉ nằm trong `src/test/.../client/banking/`.

Mock không nằm trong JAR bàn giao. Các DTO hiện có là contract typed tối thiểu của project để chạy mock; chưa phải import từ lib nội bộ SacomPay.

## Trách nhiệm

Client trả DTO. Processor kiểm nguồn tiền, số dư/hạn mức và hoàn thiện phiếu.
BeneficiaryOptions đối sánh biệt danh/tên trong danh bạ do BeneClient trả về; không đặt logic này trong fixture.
Tên lưu trong danh bạ không thay thế tên chính thức từ Name Inquiry.
customerId lấy từ ngữ cảnh xác thực, không lấy từ text hoặc field Mobile tự gửi.
Không gửi toàn bộ danh bạ hoặc số dư sang AI. Lời gọi ngoài vẫn nằm ngoài transaction DB.

## Thay mock bằng core lib

Đăng ký implementation/bean của BankInfoClient và BeneClient gọi service trong core.
Nếu DTO lib tương thích thì dùng trực tiếp khi wiring; nếu khác, map một lần tại client.
Không thêm facade chuyển tiếp account/bene hoặc viết lại HTTP/auth/timeout mà core đã xử lý.
BankingData chỉ là điểm nối cho directory/name inquiry/provider/policy còn chưa có lib thật.
Không sửa contract Mobile/AI hoặc schema DB để thay implementation.

## Chuẩn bị gọi song song

Giữ port đồng bộ, orchestration ở processor. Danh bạ được lấy tối đa một lần mỗi
lượt và truyền vào helper dưới dạng DTO. Xem [quy hoạch concurrency](client-concurrency.md)
cho nhóm lời gọi độc lập, context, timeout và điểm join. Chưa bật parallel banking.

## Chạy kiểm thử

Dùng LocalChatApplication trong test source với profile local/debug.
Fixtures cung cấp trực tiếp cả ba port để chạy local và unit test.
HTTP mock tùy chọn vẫn giữ URL/key/timeout riêng của account và bene trong test YAML:
`chat.bank-info.*`, `chat.bene.*`; banking directory dùng `chat.banking.*`.
Không fallback sang fixture sau lỗi HTTP khi endpoint đã được bật.
Xem [HTTP banking mock](banking-mock.md) cho endpoint và bộ Postman kiểm thử.
