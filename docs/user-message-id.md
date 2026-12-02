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

`chat_turn.user_message_id` là liên kết vật lý đến dòng tin USER, vẫn cần để tiếp
quản lượt cũ. Với tin mới, giá trị này bằng client_message_id. Với dữ liệu cũ, hai
giá trị có thể khác nhau; không xóa hoặc ghi lại lịch sử/replay JSON để đổi ID.

StoredChatJson đọc tin USER cũ có clientMessageId/client_msg_id thành messageId
thống nhất; tin cũ không có ID client giữ messageId đã lưu. Cursor opaque dựa trên
dòng DB thực nên vẫn đọc được trang tiếp theo. Client không tự dựng cursor.
Tin cũ có client ID không phải UUID vẫn đọc được, nhưng gửi lại request không đạt
quy tắc UUID mới sẽ bị HTTP 400; dùng phiên bản API cũ nếu cần replay loại request đó.

Không sửa changeset đã áp dụng. Giữ bốn bảng, các transaction ngắn, attempt/version
và chính sách idempotency hiện có. Trước khi nâng DB đang chạy cần sao lưu, dừng
instance cũ và chạy cùng một phiên bản ứng dụng sau migration.
