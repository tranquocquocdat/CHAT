# Định danh tin USER

Client sinh UUID chuẩn viết thường, ví dụ bằng `crypto.randomUUID()`. Request vẫn
dùng `clientMessageId`; mỗi tin mới có UUID mới, retry giữ nguyên UUID và toàn bộ
payload. UUID sai định dạng bị từ chối với HTTP 400 trước khi gọi AI.

```json
{
  "clientMessageId": "65edf0d2-00a0-4606-87f9-b2bbe8b8edcf",
  "type": "TEXT",
  "text": "Chuyển mẹ tiền chợ"
}
```

Tin USER trong response POST và GET chỉ có một ID:

```json
{
  "messageId": "65edf0d2-00a0-4606-87f9-b2bbe8b8edcf",
  "role": "USER",
  "createdAt": "2026-12-01T03:00:00Z",
  "text": "Chuyển mẹ tiền chợ",
  "draft": null
}
```

Không có `clientMessageId` trong response. SAMI vẫn dùng ID do server sinh.
FE dùng cùng UUID cho tin optimistic và kết quả, merge theo messageId trong phiên.
Trạng thái gửi/retry và ảnh xem trước cũng gắn theo messageId.

DB mới lưu USER.message_id bằng UUID của request. Liquibase
`006-scoped-message-identity` đổi PK chat_message thành `(chat_id,message_id)` và
FK chat_turn thành `(chat_id,user_message_id)` để tránh tham chiếu nhầm phiên.
Chống trùng lượt vẫn là unique `(chat_id,client_message_id)` cộng payload hash.
Một UUID có thể xuất hiện ở hai phiên độc lập; cùng UUID và payload khác trong
một phiên trả 409. Trùng ID với tin có sẵn trong phiên cũng bị từ chối.

`chat_turn.user_message_id` trỏ tới dòng USER của cùng phiên và bằng UUID client.
Cursor dùng khóa vật lý `(created_at,message_id)`; client không tự dựng cursor.

Theo xác nhận ngày 07/12/2026: chưa go-live, chưa có dữ liệu cần hỗ trợ định dạng
cũ. `ChatMapper` đọc trực tiếp response hiện hành và lấy ID/thời gian từ entity;
không còn đổi clientMessageId/client_msg_id trong JSON cũ thành messageId.
Giữ nguyên changeset Liquibase và cơ chế chống trùng/attempt/version. Không tự
xóa dữ liệu hoặc reset DB local khi refactor.
