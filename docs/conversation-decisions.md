# Quyết định điều phối hội thoại

`ConversationDecisionResolver` kết hợp response AI và snapshot phiếu đọc từ DB
để chọn một action. Resolver không gọi AI/banking hoặc ghi DB. Decision là dữ
liệu nội bộ, không bổ sung field vào response Mobile/AI.

## Luồng

1. ChatService lấy snapshot/version phiếu từ DB qua repository.start.
2. Orchestrator gửi phiếu còn mở vào taskState và gọi AI một lần. Guard lỗi AI,
   an toàn và ảnh chạy trước, giữ hành vi hiện tại.
3. Registry tìm business handler theo intent. Intent không hỗ trợ giữ phiếu và
   trả phản hồi hiện có; handler không lập phiếu được gọi trực tiếp.
4. Resolver xét bảng sau theo thứ tự, chỉ coi PENDING_INPUT/PENDING_CONFIRM là
   phiếu còn mở. Phiếu CLOSED/CANCELLED/SUCCEEDED/FAILED/RISK không được sửa lại.
5. Handler thực thi action; processor tra cứu/điền form/tính ô thiếu và status.
6. Chỉ yêu cầu đóng phiếu cũ khi đã có phiếu mới khác ID. Repository.finish kiểm
   attempt/base version rồi ghi phiếu, tin nhắn và replay trong transaction.

## Bảng decision

| Ưu tiên | Điều kiện | Action |
| --- | --- | --- |
| 1 | CANCEL, có phiếu còn mở cùng nghiệp vụ | CANCEL_DRAFT |
| 2 | CANCEL, không có phiếu còn mở | KEEP_DRAFT, thông báo chưa có phiếu để hủy |
| 3 | CANCEL, phiếu còn mở khác nghiệp vụ | KEEP_DRAFT, hỏi rõ phiếu cần hủy |
| 4 | NONE | KEEP_DRAFT |
| 5 | OTHER, cùng nghiệp vụ hoặc không có phiếu còn mở | KEEP_DRAFT |
| 6 | Khác nghiệp vụ đang mở, FILL/CORRECTION/NEW_RECIPIENT | CREATE_DRAFT; kể cả relation OTHER đã quan sát ở Azure |
| 7 | Không có phiếu còn mở, CONTINUE và không có dữ liệu mới | KEEP_DRAFT, hỏi rõ thông tin |
| 8 | Không có phiếu còn mở, NEW hoặc CONTINUE có dữ liệu | CREATE_DRAFT |
| 9 | Có phiếu cùng nghiệp vụ, NEW_RECIPIENT | CREATE_DRAFT, không mang tiền/người nhận/nội dung cũ |
| 10 | Có phiếu cùng nghiệp vụ, NEW và không phải CORRECTION | CREATE_DRAFT |
| 11 | Còn lại: cùng nghiệp vụ, CONTINUE + FILL/CORRECTION hoặc NEW + CORRECTION | UPDATE_DRAFT |

Trước dòng 6, CANCEL/NONE/OTHER đã được xét nên không áp dụng lại ở dòng 9–11.
Dữ liệu mới dùng để xét CONTINUE không có phiếu là candidate của đúng nghiệp
vụ, QR đã đọc thành công gắn với ảnh của lượt, hoặc ngân hàng/STK được AI phân
giải. Đây là kiểm có dữ liệu để khởi tạo, không thay thế kiểm tính hợp lệ/ô thiếu
trong processor. NEW có thể tạo phiếu chưa có candidate để bắt đầu hỏi bổ sung.

## Handler

| Action | Handler | Cách dùng phiếu |
| --- | --- | --- |
| CREATE_DRAFT | DomesticTransferHandler / MobileTopupHandler | Truyền previous=null vào processor |
| UPDATE_DRAFT | DomesticTransferHandler / MobileTopupHandler | Truyền phiếu cùng nghiệp vụ đang mở |
| KEEP_DRAFT | DraftLifecycleHandler | Giữ nguyên snapshot; không cập nhật version phiếu |
| CANCEL_DRAFT | DraftLifecycleHandler | Trả closeDraft=true; repository đóng phiếu và xóa current_draft_id |

Registry chỉ nhận business handler implement `ConversationHandler`, đăng ký
`@Component` và khai báo intent. Intent thiếu/trùng làm startup lỗi. AiClient lấy
intents_enabled từ cùng registry và thêm unknown.
Sau khi resolver trả decision, Orchestrator dùng switch trực tiếp:
CREATE/UPDATE gọi business handler đã chọn theo intent; KEEP/CANCEL gọi
DraftLifecycleHandler được inject riêng. Không có actions() hoặc tra cứu handler
theo intent + action. Cả ba handler vẫn nằm chung thư mục để dễ tìm.
Hai processor không còn tự xét relation/change_type để tạo phiếu mới.
Mỗi lượt vẫn lưu tin nhắn và replay; KEEP_DRAFT không có nghĩa bỏ qua lưu lượt.

Cả ba handler nằm cùng `orchestrator/handler`. `feature/transfer` và
`feature/topup` giữ processor, form và dữ liệu nghiệp vụ.

## Ví dụ

- Chuyển tiền cho mẹ → hủy chuyển tiền → nạp điện thoại: A được đóng, B được
  tạo, session trỏ B; lịch sử vẫn có A.
- Chuyển tiền → nạp điện thoại trực tiếp: tạo B từ dữ liệu lượt mới, đóng A sau
  khi có kết quả B; số tiền cũ không được mang sang.
- CONTINUE + NEW_RECIPIENT: tạo người nhận mới với draft ID mới; tiền và nội
  dung của người nhận cũ không được giữ lại nếu lượt mới không cung cấp.
- CONTINUE + FILL: cập nhật cùng draft; DB tăng version khi nội dung thay đổi.
- Retry cùng clientMessageId/payload: trả response đã lưu trước khi gọi AI hoặc
  handler, không tạo thêm draft/tin nhắn hay tăng version lần nữa.

## Giới hạn giữ nguyên

NOT_A_DOCUMENT kèm text và safety.location=image vẫn theo guard cũ, chưa mở rộng
sang dùng riêng phần text. Objection, tham chiếu AI, Q&A/handoff chưa bật. Xem
[đối chiếu contract AI](azure-contract-review.md). Không thêm field request,
response, schema DB hoặc workflow framework cho lần điều phối này.
