# Postman cho demo ChatPay local

Controller và model BE được Maven sinh từ `static/api.yaml`; collection giữ nguyên
URL/payload. Sau khi sửa spec, chạy `mvn clean compile` rồi reload Maven trong IDE.

BankInfo và Bene đã có HTTP client/cấu hình riêng trong BE, hiện dùng contract
mock cũ nên các request Postman không đổi. Cấu hình `BANK_INFO_BASE_URL` và
`BENE_BASE_URL` ở BE, không ở environment Chat của Postman. Xem
[tích hợp BankInfo/Bene](../docs/bankinfo-bene.md).

Import [SAMI-ChatPay.postman_collection.json](SAMI-ChatPay.postman_collection.json)
và [SAMI-Local.postman_environment.json](SAMI-Local.postman_environment.json).
Chọn **SAMI Local**, giữ `samiBaseUrl=http://127.0.0.1:8080` và
`samiToken=demo-alice`. Chạy từng folder theo thứ tự hoặc Run collection một iteration.
Mỗi folder tự mở và đóng phiên; khi chạy lại, bắt đầu từ bước mở phiên.

| Folder | Luồng |
| --- | --- |
| 01 | “Chuyển mẹ tiền chợ” → “500k” → retry nguyên request → sửa phiếu → lịch sử limit=2 |
| 02 | Ảnh VietQR có số tiền → phiếu kiểm tra |
| 03 | Ảnh VietQR chưa có tiền → “500k” trong cùng phiếu |
| 04 | Ảnh chữ chứa ngân hàng, STK và số tiền |
| 05 | Nạp số điện thoại → “50k” → retry → sửa SĐT/mệnh giá → lịch sử |
| 06 | Nạp 50k cho số 0981234567 trong một lượt |
| 07 | Ảnh chữ chứa SĐT và mệnh giá nạp |
| 08 | Trùng client ID với payload khác, version cũ, sai chủ phiên, cursor sai |

Collection có **39 request trong 8 folder**. Collection riêng
[SAMI-Mobile-Topup.postman_collection.json](SAMI-Mobile-Topup.postman_collection.json)
dùng cùng environment, chứa **13 request**, tương ứng folder 05–07.
PNG fixture đã nhúng base64; không cần chọn file trên máy.

POST tin trả `{chat_id,messages:[USER,SAMI]}`. Tin Sami chứa `text` và `draft`
là object hiện tại hoặc `null`. Phiếu có `task_type`, `draft_id`, `version`,
`status`, `missing_fields` cùng các trường nghiệp vụ. Không có blocks, phase,
active_draft hoặc nút lựa chọn. Form gửi ACTION chỉnh sửa theo draft ID/version.

Các biến `samiChatId`, `samiRunId`, `samiDraftId`, `samiDraftVersion` và
`samiCursor` được lưu ở collection scope. Không tạo biến trùng tên ở environment
hoặc data file. Retry giữ nguyên client ID và toàn bộ payload, kể cả version gốc
của ACTION. Các 409/404/400 trong folder 08 là kết quả mong đợi.

Mọi lượt text/ảnh mới đi qua Azure AI, kể cả ảnh chỉ có QR. Chat gửi ảnh gốc;
Azure tự đọc QR/OCR. AI lỗi thì báo lỗi lượt, không có giải mã QR hoặc fallback
trong Chat. Form edit, replay và lịch sử không gọi lại AI. Demo dừng ở phiếu kiểm
tra, không thực thi chuyển/nạp tiền hoặc MFA.

Khởi động từ repo:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
```

Key Azure nằm trong môi trường hoặc `.local/ai-remote.env` bị ignore; collection
Chat local chỉ chứa token giả. IDE dùng JDK 21, main class
`vn.sacompay.chat.ChatApplication`, working directory là gốc repo. Không cần đặt
Active profiles khi dùng mặc định `local`. Xem [tích hợp](../docs/chat-service-integration.md).

Để gọi AI trực tiếp, dùng [hướng dẫn AI Azure](AI-AZURE.md) và environment riêng
**SAMI AI Azure - Ready**. Để gọi Chat remote, dùng
[bộ Remote Chat](REMOTE-CHAT.md); bộ này có contract/xác thực riêng, không thay đổi
theo contract local. Banking mock có [collection riêng](SAMI-Banking-Mock.postman_collection.json).

Sinh lại file:

```powershell
node scripts/generate-contracts.mjs
node scripts/generate-postman.mjs
node scripts/generate-ai-postman.mjs
```

Các số kiểm thử trước 26/11/2026 áp dụng contract cũ. Việc sinh collection mới
không xác nhận đã chạy toàn bộ request live; xem [verification](../docs/verification.md)
cho kết quả thực tế theo ngày.
