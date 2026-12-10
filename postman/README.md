# Postman cho demo ChatPay local

**Biến phiên:** Open session tự lưu response.chatId vào collection và environment
đang chọn dưới tên samiChatId. Các request sau lấy state ở collection, ghi vào
request scope để environment cũ không ghi đè. URL vẫn hiển thị placeholder
`{{samiChatId}}`; Postman thay giá trị khi gửi, không cần tự nhập query param.
Close session xóa state và samiChatId trong environment. Nếu chưa mở/đã đóng
phiên, script báo chạy Open session trước; không tự tạo phiên ngầm. Import lại
collection để nhận script mới, chạy Open session rồi mới gọi các bước tiếp theo.

**Mapping Mobile cập nhật:** ChatPay có 15 folder / 77 request; Mobile-Topup có
6 folder / 29 request. Chọn SAMI Local và chạy từ bước mở phiên. Các ca cần xem:

| Folder ChatPay | Ca kiểm tra |
|---|---|
| 08 | Retry/conflict, quyền phiên, cursor và clientMessageId sai UUID |
| 09 | Trùng biệt danh mẹ → chọn bằng TEXT → replay → lịch sử |
| 10 | Thiếu mệnh giá → chỉ gợi ý mặc định → khách chọn bằng TEXT |
| 11 | Thiếu ngân hàng/STK, danh bạ trống → bổ sung bằng TEXT |
| 12 | Chuyển anh Cường 500k → hai người nhận → chọn bằng TEXT |
| 13 | Đã có mệnh giá nhưng thiếu SĐT → không hiện lưới → bổ sung SĐT |
| 14 | Thiếu cả số tiền/STK/ngân hàng → một đoạn hướng dẫn từ Chat → bổ sung cùng phiếu |
| 15 | Nạp thiếu SĐT/mệnh giá → nhập SĐT → hiện lưới 3 cột → chọn bằng TEXT → replay → lịch sử |

Postman chỉ kiểm dữ liệu, không tự render UI. [Mapping Chat → Mobile](../docs/mobile-rendering.md)
quy định khi nào hiện/ẩn option và bàn giao nghiệp vụ. Response USER chỉ có
messageId bằng UUID client; retry giữ nguyên UUID và payload.

**Định danh USER cập nhật 01/12/2026:** request gửi clientMessageId UUID chuẩn viết
thường; USER.messageId trong response bằng UUID đó, không còn clientMessageId
trong response. Import lại collection; script kiểm cả hai điều kiện. Chạy BE đã
nâng Liquibase 006; retry giữ nguyên UUID/body. Xem [chi tiết](../docs/user-message-id.md).

**Thứ tự tin nhắn:** lịch sử được kiểm theo
`(createdAt,messageId)`, cursor mới do server cấp. Các collection trong source
phải gọi BE đã build cùng bản thử. BE và DB H2 local đã được cập nhật sau khi sao lưu.
Checkpoint trước thay đổi là `1de55ca`. Xem [thiết kế thử nghiệm](../docs/superpowers/plans/2026-11-30-message-timeline.md).

Controller và model BE được Maven sinh từ `static/api.yaml`; collection giữ nguyên
URL/payload. Sau khi sửa spec, chạy `mvn clean compile` rồi reload Maven trong IDE.

BankInfo và Bene đã có HTTP client/cấu hình riêng trong BE, hiện dùng contract
mock cũ nên các request Postman không đổi. Cấu hình `BANK_INFO_BASE_URL` và
`BENE_BASE_URL` ở BE, không ở environment Chat của Postman. Xem
[tích hợp BankInfo/Bene](../docs/bankinfo-bene.md).

Import [SAMI-ChatPay.postman_collection.json](SAMI-ChatPay.postman_collection.json)
và [SAMI-Local.postman_environment.json](SAMI-Local.postman_environment.json).
Chọn **SAMI Local**, giữ `samiBaseUrl=http://127.0.0.1:8080` và
`AccessToken=demo-alice`. Chạy từng folder theo thứ tự hoặc Run collection một iteration.
Mỗi folder tự mở và đóng phiên; khi chạy lại, bắt đầu từ bước mở phiên.

Import lại environment SAMI Local để có bộ header chuẩn (Authorization, Signature,
X-RequestTime, X-DeviceId, X-TraceId, X-Nonce, X-AppVersion, X-Device-Platform,
X-LanguageCode, X-Forwarded-For, User-Agent và Content-Type). Timestamp/trace/nonce
tự tạo cho mỗi lần gọi; UUID tin giữ nguyên khi retry. Ngôn ngữ lấy từ
`X-LanguageCode`, body mới không có `language`. Signature demo chưa được ký/xác minh.
Xem [quy tắc header, bảo mật và retry](../docs/mobile-headers.md).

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

POST tin trả `{chatId,messages:[USER,SAMI]}`. Tin Sami chứa `text` và `draft`
là object hiện tại hoặc `null`. Phiếu có `taskType`, `draftId`, `version`,
`status`, `missingFields` cùng các trường nghiệp vụ. Không có blocks, phase,
active_draft hoặc nút lựa chọn. Form gửi ACTION chỉnh sửa theo draft ID/version.

Các biến `samiChatId`, `samiDraftId`, `samiDraftVersion` và
`samiCursor` được lưu ở collection scope. Không tạo biến trùng tên ở environment
hoặc data file. Retry giữ nguyên client ID và toàn bộ payload, kể cả version gốc
của ACTION. Các 409/404/400 trong folder 08 là kết quả mong đợi.

`clientMessageId` là UUID thuần do client tạo, không gắn hậu tố và không phụ thuộc
tenant/chat ID. FE dùng `crypto.randomUUID()`. Postman sinh UUID trong pre-request
script của từng request gửi mới, lưu vào biến collection `samiMessageId_*`.
Tên biến chỉ phân biệt bước demo; giá trị gửi đến BE chỉ là UUID.
Hai bước Retry và ca kiểm tra trùng ID dùng lại UUID của request gốc;
nếu chưa chạy request gốc thì script báo lỗi thay vì gửi ID rỗng.
Không dùng request gửi mới để thử retry; hãy chọn request Retry tương ứng.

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

## CamelCase Mobile–Chat — 30/11/2026

API local dùng camelCase ở mọi cấp: chatId, clientMessageId, messageId,
draftId, taskType, missingFields, image.mediaType/dataBase64, nextCursor/hasMore.
OpenAPI YAML là nguồn chuẩn; không sửa generated Java. Import lại hai collection
ChatPay/Mobile-Topup để cập nhật body và test script; environment SAMI Local giữ nguyên.

Giá trị trong missingFields là mã nghiệp vụ hiện hành (ví dụ account_no,
phone_number, source_account); tên property JSON đổi nhưng các mã này không đổi.
AI, banking upstream và bộ Remote Chat có contract riêng, vẫn giữ wire của chúng.
StoredChatJson đọc snapshot/replay snake_case cũ thành DTO camelCase, không cập nhật DB
khi đọc. Request live chỉ nhận camelCase; request cũ phải dùng đúng phiên bản service
tương ứng. Không đổi payload của cùng clientMessageId khi retry, kể cả sau nâng cấp.

## Chọn người nhận và mệnh giá — 01/12/2026

Import lại collection ChatPay (14 folder, 70 request) và Mobile-Topup (5 folder, 22 request). Folder 09 kiểm người nhận trùng tên → chọn → retry → lịch sử; folder 10 kiểm mệnh giá gợi ý → khách chọn → lịch sử. Folder 09 dùng chủ phiên demo-duplicate riêng. Chạy từ bước mở phiên. Default là gợi ý, không tự điền tiền; xem [contract](../docs/draft-options.md).

Folder 08–13 có 33 response mẫu lấy từ lần chạy live với dữ liệu giả lập. Mở
request rồi xem **Examples** để đối chiếu. File nguồn mẫu ở
[examples/mobile-mapping.responses.json](examples/mobile-mapping.responses.json);
generator giữ lại các mẫu khi sinh collection. Header xác thực đã loại khỏi mẫu.
# API sửa phiếu và đồng bộ kết quả

Collection hiện dùng POST messages chỉ cho TEXT/IMAGE. Sửa form, bấm người nhận
và chọn mệnh giá đều dùng PATCH /chats/{chatId}/drafts/{draftId}, gửi
requestId/version/changes và nhận một tin SAMI. Không sinh tin USER cho thao tác này.
Các request có script sinh UUID; retry giữ nguyên UUID, version và body.

Folder **16 - Mobile-reported transaction result** chuẩn bị phiếu rồi gọi POST .../drafts/{draftId}/result. Mobile gửi requestId, executedVersion, transactionId, status (SUCCEEDED hoặc FAILED); completedAt là thời gian ISO-8601 tùy chọn. Chat lưu một TRANSFER_SYSTEM hoặc TOPUP_SYSTEM và trả lại message để append/merge. Không gọi Transaction Service hoặc AI. Retry giữ nguyên ID và body; không thực thi lại giao dịch tài chính.

## Đọc ảnh đã lưu

Sau IMAGE, script lưu attachment.url vào samiImageUrl. Gọi bước
`02b - Read stored original image` trước Close session, dùng cùng Authorization
và header chuẩn. URL: `{{samiBaseUrl}}{{samiImageUrl}}`. TEXT không có bước upload.

Mở session: POST `/sami/v1/chats` không cần body. Chat đọc customerId/userName qua
ContextUtils do SacomPay common cung cấp. Bản độc lập dùng context giả và không cần
AccessToken; header Authorization giữ làm template cho môi trường tích hợp.
