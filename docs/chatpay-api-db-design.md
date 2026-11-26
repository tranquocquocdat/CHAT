# SAMI ChatPay — API và dữ liệu hiện hành

Cập nhật ngày 26/11/2026. Demo hỗ trợ chuyển tiền và nạp điện thoại đến phiếu
kiểm tra: text/ảnh, bổ sung thông tin, sửa qua form, lịch sử và retry. Luồng source
chi tiết ở [typed-chat-flow.md](typed-chat-flow.md); schema wire đầy đủ ở
[Chat OpenAPI](../contracts/chat-service.openapi.json).

## HTTP API

Mọi endpoint kiểm chủ phiên. Profile local/demo dùng bearer giả
`demo-alice`, `demo-bob`, `demo-empty` hoặc `demo-duplicate`; đây không phải xác
thực production.

| Method/path | Kết quả |
| --- | --- |
| `POST /sami/v1/chats` | 201: `{chat_id,messages,config}`; lời chào là sequence 1 |
| `POST /sami/v1/chats/{chatId}/messages` | 200: `{chat_id,messages:[user,sami]}` sau khi commit hoặc replay |
| `GET /sami/v1/chats/{chatId}/messages?limit=20&before=<cursor>` | 200: `{items,next_cursor,has_more}` |
| `DELETE /sami/v1/chats/{chatId}` | 204: đóng phiên, đánh dấu lượt PENDING là FAILED |

Open không cần nội dung nghiệp vụ. Config gồm `image_enabled`, `image_limit_bytes`
và `text_limit`. Giới hạn mặc định là 500 ký tự và 2 MiB PNG/JPEG. Tiền dùng số
nguyên VND; STK và SĐT dùng chuỗi để giữ số 0 đầu.

```json
{
  "client_msg_id": "client-turn-1",
  "type": "TEXT",
  "text": "Chuyển mẹ tiền chợ",
  "language": "vi"
}
```

IMAGE dùng `image:{media_type,data_base64}` và text tùy chọn trong cùng request.
Chat kiểm định dạng/kích thước, gửi ảnh gốc đến AI; không giải mã QR cục bộ hoặc
fallback khi AI lỗi. Azure có thể trả QR đã đọc qua `image.qr_transfer`. Với chữ
trong ảnh, ứng viên vẫn cần evidence thuộc phần chữ AI mô tả. Chat kiểm trường,
ngân hàng hỗ trợ và Name Inquiry trước khi cho phiếu đủ thông tin.

Form gửi ACTION sửa đúng phiếu/phiên bản; không gọi AI cho ACTION:

```json
{
  "client_msg_id": "client-edit-1",
  "type": "ACTION",
  "action": {
    "type": "EDIT_DRAFT",
    "draft_id": "draft-1",
    "version": 1,
    "changes": {"amount": 500000}
  }
}
```

`action.type` có thể bỏ qua và được hiểu là EDIT_DRAFT. Các trường sửa được là
bank_code/account_no/amount/reference/source_account_ref cho chuyển tiền và
phone_number/amount/source_account_ref cho nạp điện thoại. Không có action chọn
option, xác nhận thanh toán hoặc MFA.

## Tin nhắn và phiếu

POST, lời chào và history dùng cùng model tin nhắn:

| Field | Ý nghĩa |
| --- | --- |
| `message_id` | ID server ổn định, dùng để merge POST/history/replay |
| `sequence` | Thứ tự duy nhất trong phiên, không dựa vào timestamp |
| `role` | USER hoặc SAMI |
| `created_at` | Thời điểm hiển thị |
| `client_msg_id` | Liên hệ tin USER với request của client khi có |
| `text` | Nội dung để render trực tiếp |
| `attachment` | Metadata media_type khi có ảnh; không có ảnh gốc trong history |
| `draft` | Luôn object/null trên SAMI; USER trả null |

Mỗi tin SAMI phản ánh phiếu hiện tại sau lượt đó. Tin SAMI có sequence mới nhất
quyết định form đang mở; null đóng form dù history còn snapshot cũ. React chỉ cho
sửa thẻ của tin SAMI mới nhất. Không có blocks, active_draft, phase hoặc turn_id
ở response public.

Hai loại phiếu cùng có `task_type`, `draft_id`, `version`, `status`,
`missing_fields`, `source_account` và `amount`. Trạng thái là PENDING_INPUT hoặc
PENDING_CONFIRM; đủ ô chưa đủ để bỏ qua kiểm hạn mức/số dư.

| task_type | Trường hiển thị riêng |
| --- | --- |
| `transfer.domestic` | target_bank, target_account, beneficiary_name, transfer_content |
| `mobile.topup` | phone_number, provider_code, provider_name, fee, total_amount |

Tên người nhận lấy từ Name Inquiry. Nhà mạng/phí/tổng tiền lấy từ catalog và quy
tắc nghiệp vụ. AI không sở hữu nguồn tiền, số dư, danh bạ hoặc kết quả lookup.

## Bốn bảng nghiệp vụ

Oracle là DB của profile demo; local dùng H2 ở chế độ Oracle. Spring Data JPA giữ
entity/repository; Liquibase quản lý schema và Hibernate chỉ validate. Các entity
DB tách khỏi record AI/API.

| Bảng | Cột và vai trò chính |
| --- | --- |
| `chat_session` | chat_id, owner_id, state, next_seq, current_draft_id; điểm khóa dòng để điều phối phiên |
| `chat_message` | message_id, chat_id, seq, created_at, body_json CLOB; snapshot tin bất biến |
| `chat_turn` | turn_id, chat_id, client_message_id, payload_hash, state, attempt_token, deadline, base_draft_id, base_version, user_message_id, replay_json CLOB |
| `transfer_draft` | draft_id, chat_id, version, task_type, body_json CLOB; một dòng hiện tại cho mỗi phiếu chuyển tiền hoặc nạp điện thoại |

Unique `(chat_id,seq)` giữ thứ tự tin; index `(chat_id,seq DESC)` phục vụ history.
Unique `(chat_id,client_message_id)` chống trùng lượt; index
`(chat_id,state,deadline)` hỗ trợ tìm lượt chờ. Session chỉ trỏ current_draft_id;
lịch sử phiên bản nằm trong tin SAMI, kết quả retry nằm trong replay_json.

Changelog đã áp dụng không bị sửa khi đơn giản hóa source. Cột image_failures cũ
có thể còn vật lý nhưng không được map/dùng trong runtime. `StoredChatJson` chiếu
snapshot/replay JSON cũ về model hiện tại khi đọc, không ghi lại lịch sử. Xem
[database-liquibase.md](database-liquibase.md) về tiếp nhận DB cũ và migration.

## Hai transaction, retry và cursor

1. Khóa dòng session, kiểm ownership/state và lượt trùng; ghi tin khách cùng lượt
   PENDING. Commit trước lời gọi AI hoặc banking HTTP.
2. Xử lý một lượt ở ngoài transaction. TEXT/IMAGE gọi AI một lần; ACTION sửa form
   được xử lý cục bộ. Kiểm ứng viên, lookup và điều kiện nghiệp vụ.
3. Transaction cuối khóa session, kiểm attempt token/deadline cùng base draft
   ID/version; ghi snapshot SAMI, draft hiện tại và replay rồi chuyển COMPLETE.

Không giữ transaction xuyên lời gọi ngoài, không dùng Redis/local lease. Cùng ID
và payload replay kết quả COMPLETE với cùng ID tin và phiên bản phiếu. Payload
khác trả IDEMPOTENCY_CONFLICT. PENDING còn hạn trả TURN_IN_PROGRESS; sau deadline,
retry đúng ID/payload có thể tiếp quản nếu base còn khớp. Attempt cũ hoặc phiên đã
đóng không được hoàn tất muộn. Lượt FAILED trả TURN_FAILED và cần tin mới.

History kiểm chủ phiên, cursor thuộc đúng chat và sequence có thật. Truy vấn
sequence nhỏ hơn cursor, lấy limit+1 tin mới nhất rồi trả items theo thứ tự cũ →
mới. `next_cursor` trỏ tin cũ nhất đã trả; hết trang là null/false. React merge ID,
prepend và giữ vị trí cuộn; response đến sau khi đóng/đổi phiên bị bỏ qua.

Lỗi API dùng `{code,message,retryable}`. Các lỗi cần phân biệt gồm INVALID_REQUEST,
CHAT_NOT_FOUND, STALE_DRAFT, IDEMPOTENCY_CONFLICT, TURN_IN_PROGRESS, TURN_FAILED và
INVALID_CURSOR. HTTP status và giới hạn đầy đủ nằm trong OpenAPI.

## Adapter Chat từ xa

`frontend/src/remote-api.ts` là boundary riêng cho API Chat triển khai từ xa: wire
gốc có blocks/multipart và envelope khác. Adapter chỉ xuất model compact ở trên
cho UI. Remote history được chia trang từ danh sách server; không phải Oracle
keyset của Chat local. Đóng popup chỉ dọn state adapter vì API remote không công
bố DELETE. Xem [remote-chat-integration.md](remote-chat-integration.md).
