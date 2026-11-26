# Nội dung Chat trả cho React

Contract happy case ngày 26/11/2026 thay thế model blocks/phase trước đây.
POST trả `chat_id` và `messages` của một lượt, không trả lại toàn bộ hội thoại.
GET lịch sử mới trả các tin cũ theo cursor.

| Tình huống | Tin Sami | draft |
| --- | --- | --- |
| Mở phiên | Lời chào | null |
| Chuyển tiền thiếu ngân hàng | Hỏi ngân hàng nhận | Phiếu PENDING_INPUT, missing_fields tương ứng |
| Thiếu STK | Hỏi STK | Phiếu giữ thông tin đã có |
| Thiếu tiền | Hỏi số tiền | Phiếu giữ thông tin đã có |
| Tra cứu người nhận chưa có kết quả | Hỏi kiểm tra ngân hàng/STK | Phiếu chưa đủ điều kiện kiểm tra |
| Nạp điện thoại thiếu SĐT | Hỏi SĐT | Phiếu nạp PENDING_INPUT |
| Nạp thiếu/sai mệnh giá | Hỏi mệnh giá hợp lệ | Phiếu nạp, amount null |
| Đủ dữ liệu và qua kiểm tra | Mời kiểm tra lại phiếu | PENDING_CONFIRM |
| Số dư/hạn mức chưa phù hợp | Câu thông báo để sửa phiếu | PENDING_INPUT |
| ACTION sửa form | Kết quả kiểm tra sau sửa | Snapshot mới, version tăng khi dữ liệu thay đổi |
| AI lỗi/ảnh không đọc được | Thông báo gửi lại hoặc nhập text | Giữ nguyên phiếu hiện hành hoặc null |
| Intent chưa hỗ trợ | Hỏi chuyển tiền hay nạp điện thoại | Giữ nguyên phiếu |
| AI xác định hủy phiếu | Xác nhận đã hủy | null |
| Retry lượt COMPLETE | Tin đã lưu, cùng ID | Snapshot đã lưu |

Mỗi tin Sami luôn có `text` và `draft` object/null. React render text trước, rồi
form theo `draft.task_type`. Chỉ form trên tin Sami mới nhất được sửa. History
có thể chứa snapshot cũ chỉ đọc. Đóng phiếu qua draft:null làm form cũ vô hiệu.

Ảnh/QR luôn gọi AI. Chat không giải mã QR, không xử lý fallback. Không có block
notice, amount_suggestions, option_list hoặc bộ máy phản đối thông tin. Trường
cần sửa được nhập trực tiếp trên form; version cũ trả409 STALE_DRAFT.

Xem [schema](../contracts/chat-service.openapi.json) và
[luồng source](typed-chat-flow.md).
