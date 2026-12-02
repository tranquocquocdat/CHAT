# Nội dung Chat trả cho Mobile

Xem [mapping chi tiết](mobile-rendering.md) cho từng trường thiếu, điều kiện
hiện/ẩn lựa chọn và các folder Postman tương ứng. Các câu hỏi là text do Chat
quyết định, không phải enum mà Mobile cần so sánh.

Contract camelCase thay thế model blocks/phase trước đây.
POST trả `chatId` và `messages` của một lượt, không trả lại toàn bộ hội thoại.
GET lịch sử mới trả các tin cũ theo cursor.

| Tình huống | Tin Sami | draft |
| --- | --- | --- |
| Mở phiên | Lời chào | null |
| Chuyển tiền thiếu ngân hàng | Hỏi ngân hàng nhận | Phiếu PENDING_INPUT, missingFields tương ứng |
| Thiếu STK | Hỏi STK | Phiếu giữ thông tin đã có |
| Thiếu tiền | Hỏi số tiền | Phiếu giữ thông tin đã có |
| Chuyển tiền chỉ thiếu amount | BE ghép câu hỏi với STK/ngân hàng đã kiểm chứng; Mobile hiển thị nguyên text, không tạo câu hỏi mới | PENDING_INPUT, amount=null, missingFields=[amount] |
| Tra cứu người nhận chưa có kết quả | Hỏi kiểm tra ngân hàng/STK | Phiếu chưa đủ điều kiện kiểm tra |
| Nạp điện thoại thiếu SĐT | Hỏi SĐT | Phiếu nạp PENDING_INPUT |
| Nạp thiếu cả SĐT và mệnh giá | BE trả một đoạn hướng dẫn đủ hai trường; Mobile không lặp hướng dẫn và chưa hiện lưới mệnh giá | PENDING_INPUT, phoneNumber=null, amount=null |
| Nạp thiếu/sai mệnh giá | Hỏi mệnh giá hợp lệ | Phiếu nạp, amount null |
| Đủ dữ liệu và qua kiểm tra | Mời kiểm tra lại phiếu | PENDING_CONFIRM |
| Số dư/hạn mức chưa phù hợp | Câu thông báo để sửa phiếu | PENDING_INPUT |
| ACTION sửa form | Kết quả kiểm tra sau sửa | Snapshot mới, version tăng khi dữ liệu thay đổi |
| AI lỗi/ảnh không đọc được | Thông báo gửi lại hoặc nhập text | Giữ nguyên phiếu hiện hành hoặc null |
| Intent chưa hỗ trợ | Hỏi chuyển tiền hay nạp điện thoại | Giữ nguyên phiếu |
| AI xác định hủy phiếu | Xác nhận đã hủy | null |
| Retry lượt COMPLETE | Tin đã lưu, cùng ID | Snapshot đã lưu |

Tin Sami có nội dung `text` và `draft` object/null. Mobile hiển thị tin nhắn và
hướng dẫn từ `missingFields`, không render form trong chat. Tin Sami mới nhất
quyết định phiếu hiện tại; snapshot cũ không ghi đè trạng thái mới.
Chỉ điều hướng theo `draft.taskType` khi PENDING_CONFIRM, missingFields rỗng và
dữ liệu hợp lệ. Điều hướng không đồng nghĩa giao dịch đã thực thi hoặc thành công.

Ảnh/QR luôn gọi AI. Chat không giải mã QR, không xử lý fallback. Không có block
notice, amount_suggestions, option_list hoặc bộ máy phản đối thông tin. Trường
cần sửa được nhập trên màn nghiệp vụ qua ACTION; version cũ trả 409 STALE_DRAFT.

Ngôn ngữ lấy từ `X-LanguageCode` theo [chuẩn header](mobile-headers.md).

Xem [schema](../contracts/chat-service.openapi.json) và
[luồng source](typed-chat-flow.md).

## Lựa chọn bổ sung — 01/12/2026

Thiếu/trùng người nhận: phiếu chuyển tiền có `beneficiaryOptions` theo chủ phiên, tối đa 10. Phiếu nạp có `amountOptions/defaultAmount`, `amount` vẫn null nếu khách chưa chọn. Lựa chọn chỉ bấm được ở tin Sami hiện tại, trạng thái PENDING_INPUT. Bấm chọn hiện trong ô nhập rồi tự gửi TEXT; xem [contract](draft-options.md).
