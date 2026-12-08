# SAMI ChatPay — API và dữ liệu hiện hành

Nguồn chuẩn: [OpenAPI](../contracts/chat-service.openapi.json),
[contract Mobile–Chat](team-contract.md), [header](mobile-headers.md).

## HTTP API và model tin nhắn

| Method/path | Response |
| --- | --- |
| POST /sami/v1/chats | 201 `{chatId,messages,config}` |
| POST /sami/v1/chats/{chatId}/messages | 200 `{chatId,messages:[USER,SAMI]}` |
| GET /sami/v1/chats/{chatId}/messages | 200 `{items,nextCursor,hasMore}` |
| DELETE /sami/v1/chats/{chatId} | 204, body rỗng |

| Field | Ý nghĩa |
| --- | --- |
| messageId | USER bằng UUID client của request; SAMI do server sinh. Ổn định để merge POST/history/replay |
| role | USER hoặc SAMI |
| createdAt | Thời gian do server cấp, ISO-8601; là khóa thứ tự chính |
| text | Nội dung hiển thị |
| attachment | Metadata mediaType của ảnh, không chứa ảnh gốc |
| draft | Snapshot typed hoặc null; tin Sami mới nhất quyết định phiếu hiện tại |

Thứ tự tăng dần là (createdAt,messageId). Phải so thời điểm sau parse ISO-8601;
không so chuỗi ngày giờ. Cùng khóa này dùng để phân trang và chọn phiếu mới nhất.
Mỗi lần ghi, dưới khóa dòng session, Chat dùng max(clock, timestamp mới nhất + 1 ms).
Không giữ bộ đếm thứ tự riêng; giữ tính nhân quả khi đồng hồ lùi.

## Phiếu và bàn giao nghiệp vụ

Phiếu có taskType, draftId, version, status, missingFields, sourceAccount, amount.
Transfer dùng targetBank/targetAccount/beneficiaryName/transferContent; topup dùng
phoneNumber/providerCode/providerName/fee/totalAmount. Tiền là số nguyên VND,
STK/SĐT là chuỗi. Tên chính thức lấy từ tra cứu, không do Mobile/AI tự quyết định.

Chat hiển thị tin và hướng dẫn bổ sung; form chỉnh sửa nằm ở màn nghiệp vụ.
PENDING_CONFIRM cùng dữ liệu hợp lệ cho phép Mobile bàn giao, không xác nhận
đã thực thi hoặc thành công. ACTION EDIT_DRAFT không gọi AI.

## Bốn bảng nghiệp vụ

| Bảng | Cột/vai trò chính |
| --- | --- |
| chat_session | chat_id, customer_id, user_name, state, current_draft_id; khóa dòng điều phối phiên |
| chat_message | PK (chat_id,message_id), created_at, body_json CLOB; lưu tin/snapshot |
| chat_turn | turn_id, chat_id, client_message_id, payload_hash, state, attempt_token, deadline, base_draft_id, base_version, user_message_id, replay_json |
| transfer_draft | draft_id, chat_id, version, task_type, body_json; trạng thái phiếu hiện tại |

Index (chat_id,created_at,message_id) phục vụ history/keyset.
Unique (chat_id,client_message_id) bảo vệ chống trùng lượt.
FK chat_turn(chat_id,user_message_id) trỏ đúng dòng tin trong phiên. Với tin mới,
user_message_id bằng client_message_id; giữ liên kết riêng để đọc/tiếp quản dữ liệu
cũ. Không có clientMessageId trong response. Xem [migration 006](user-message-id.md).
Index (chat_id,state,deadline) phục vụ lượt chờ.
JPA entity tách khỏi DTO; Liquibase quản lý schema, Hibernate validate.

## Hai transaction và cursor

1. Khóa phiên, kiểm chủ phiên/state/ID/hash; ghi USER và lượt PENDING rồi commit.
2. Gọi AI hoặc xử lý ACTION/tra cứu nghiệp vụ ngoài transaction.
3. Khóa phiên, kiểm attempt/deadline/base draft/version; ghi SAMI/phiếu/replay,
   chuyển COMPLETE rồi commit. Không giữ transaction xuyên HTTP.

GET xác minh cursor gắn đúng phiên và mốc thời gian/ID tồn tại. Truy vấn các cặp
nhỏ hơn cursor, lấy limit+1 theo thứ tự giảm dần rồi đảo trang thành cũ → mới.
nextCursor đại diện tin cũ nhất đã trả; hết trang là null/false.
Mobile merge theo messageId, prepend và giữ vị trí cuộn. Cursor phiên bản cũ hết
hiệu lực, phải tải lại trang mới nhất. Không tự dựng cursor từ messageId.

Lịch sử/snapshot/replay cũ được đọc qua StoredChatJson, không ghi lại payload khi
đọc. Khi nâng cấp schema, migration bảo toàn thứ tự lịch sử theo thời gian.
Cần sao lưu và dừng writer phiên bản cũ trước nâng cấp; không chạy lẫn schema.
DB H2 local đã nâng cấp; Oracle chưa được kiểm thử thực tế.

Service vẫn lưu phiên, phiếu, lịch sử và replay trong DB. Instance không cần giữ
trạng thái phiên trong RAM; việc bỏ bộ đếm không xóa cơ chế chống trùng hoặc fencing.

## Lựa chọn trong phiếu — 01/12/2026

Bổ sung typed `beneficiaryOptions` và `amountOptions/defaultAmount` trong DTO và snapshot JSON hiện có. Không thêm bảng/cột/migration. Default không tự điền amount. [Chi tiết Mobile](draft-options.md).
