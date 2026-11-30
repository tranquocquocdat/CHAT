# Tích hợp React với Chat Service local

Contract Chat lấy từ `chat-service/src/main/resources/static/api.yaml`.
Maven sinh controller/delegate/model; JSON snapshot đọc trực tiếp YAML bằng
`scripts/export-chat-openapi.mjs` tại
[chat-service.openapi.json](../contracts/chat-service.openapi.json). Mốc demo là
text/ảnh qua Azure AI đến phiếu chuyển tiền hoặc nạp điện thoại để khách kiểm tra.
Form chỉnh sửa trực tiếp, lịch sử và retry cơ bản được giữ lại.

| Endpoint | Kết quả |
| --- | --- |
| POST `/sami/v1/chats` | 201 `{chat_id,messages,config}` |
| POST `/sami/v1/chats/{id}/messages` | 200 `{chat_id,messages:[USER,SAMI]}` |
| GET `/sami/v1/chats/{id}/messages?limit=20&before=...` | `{items,next_cursor,has_more}` |
| DELETE `/sami/v1/chats/{id}` | 204 |

`config` chỉ ở response mở phiên, gồm `image_enabled`, `image_limit_bytes`,
`text_limit`. Token giả `Bearer demo-alice`/`demo-bob` chỉ dùng trong profile
local/demo. Mỗi endpoint kiểm chủ phiên; truy cập phiên người khác trả 404.

Tin nhắn có `message_id`, `sequence`, `role` (`USER`/`SAMI`), `created_at`, `text`.
Tin khách có `client_msg_id` và có thể có `attachment:{media_type}`. Mỗi tin Sami
luôn có `draft` là snapshot object hoặc `null`; không có trạng thái thứ ba qua
việc bỏ field. Response mới không có blocks, phase, active_draft, turn_id hoặc
image_enabled theo lượt. Cả POST/replay/GET dùng cùng ID tin server.

## Gửi và chỉnh phiếu

```json
{"client_msg_id":"demo-1","type":"TEXT","text":"Chuyển mẹ tiền chợ","language":"vi"}
```

Gửi “500k” với ID mới trong cùng phiên bổ sung cùng phiếu. Phiếu chuyển tiền có
`task_type:"transfer.domestic"`; phiếu nạp có `task_type:"mobile.topup"`.
Cả hai có `draft_id`, `version`, `status`, `missing_fields`. Tiền là số nguyên VND;
STK/SĐT là chuỗi. `PENDING_CONFIRM` là phiếu đủ điều kiện kiểm tra, không phải
giao dịch đã thực hiện.

```json
{"client_msg_id":"demo-edit-1","type":"ACTION","action":{"type":"EDIT_DRAFT","draft_id":"current-id","version":2,"changes":{"amount":600000}}}
```

`action.type` có thể bỏ; khi có chỉ nhận `EDIT_DRAFT`. Transfer cho sửa
`bank_code`, `account_no`, `amount`, `reference`, `source_account_ref`;
topup cho sửa `phone_number`, `amount`, `source_account_ref`. Gửi các field đã
thay đổi. Chat kiểm ID/version, xác thực và kiểm nghiệp vụ; form edit không gọi AI.
Không có action chọn option, quick reply hoặc gợi ý mệnh giá.

## Ảnh và AI

IMAGE dùng JSON `{client_msg_id,type:"IMAGE",text?,language?,image:{media_type,data_base64}}`.
Chỉ nhận PNG/JPEG và giới hạn trong config. React giữ preview local; lịch sử chỉ
có metadata đính kèm. Backend xử lý ảnh trong bộ nhớ của lượt, không tạo file
ảnh tạm hoặc lưu base64 vào lịch sử.

Chat gửi text/ảnh gốc đến Azure `/internal/ai/v1/understand` đúng một lần cho lượt
mới. Azure tự đọc QR/OCR, trả candidates/evidence và `image.qr_transfer` nếu có.
Chat không giải mã QR hoặc fallback khi AI lỗi. Chat chuẩn hóa/kiểm evidence,
tra bank/account trong banking mock và dựng phiếu. Danh bạ, JWT, owner, tài khoản
nguồn và số dư không gửi vào ngữ cảnh AI. task_state chỉ chứa trạng thái ô,
loại/version/status phiếu và câu hỏi trước.

## Append, retry và lịch sử

React sinh client ID một lần khi gửi. Khi nhận response, merge tin khách theo
client ID và tin server theo `message_id`. Retry giữ nguyên ID và toàn bộ payload;
lượt hoàn tất replay đúng response đã lưu, không thêm tin hoặc version. Payload
khác với cùng ID trả 409 `IDEMPOTENCY_CONFLICT`. Lượt PENDING trả 409
`TURN_IN_PROGRESS`; form dùng version cũ trả 409 `STALE_DRAFT`.

GET dùng cursor theo sequence. Mỗi trang cũ→mới; `next_cursor` trỏ đến tin cũ nhất
đã trả. Prepend trang cũ, giữ vị trí cuộn và merge theo server ID. Hết trang trả
`has_more:false,next_cursor:null`. Bỏ response muộn nếu phiên UI đã đổi/đóng.
Snapshot phiếu cũ chỉ để đọc; form dùng phiếu mới nhất.

DB giữ bốn bảng, JPA/Liquibase, hai transaction ngắn và khóa dòng session. Không
giữ transaction qua AI. attempt/base-version kiểm trước khi ghi lượt; lượt đã
hoàn tất replay từ DB. Không thay đổi schema để đơn giản hóa response.

Chạy [Postman local](../postman/README.md), hoặc sau khi các service sẵn sàng:

```powershell
node scripts/remote-ai-smoke.mjs
node scripts/topup-smoke.mjs
```

`CHAT_BASE_URL` mặc định là proxy React `http://127.0.0.1:5173`; có thể đặt
`http://127.0.0.1:8080` để gọi trực tiếp Java. Xem [verification](verification.md)
cho các lệnh đã thực sự chạy. Chat remote là tích hợp khác, xem
[remote-chat-integration.md](remote-chat-integration.md).
