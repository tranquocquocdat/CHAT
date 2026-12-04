# Refactor theo feature và intent

Hướng đã được chủ dự án chọn: dễ bổ sung intent và Q&A, giữ nguyên chuyển tiền/nạp điện thoại hiện tại.

1. Chuyển AI client/model/mapper về `ai/client`, `ai/dto`, `ai/mapper`; DTO con giữ request/response/component.
2. Gom processor, form, draft và DTO ứng viên vào `feature/transfer` và `feature/topup`; tách external HTTP client ra `client`. Giữ model dùng chung, generated API, persistence và migration.
3. Thay switch trong ConversationOrchestrator bằng ConversationOrchestrator và IntentHandlerRegistry. Spring inject danh sách handler; trùng intent phải lỗi khởi tạo. Dùng IntentContext typed và ProcessedTurn hiện có, không thêm DTO kết quả trùng.
4. Transfer/Topup handler bọc processor hiện tại. Chỉ handler có draftType tham gia quy tắc fill/none/cancel của phiếu. Handler không có draftType là điểm mở rộng Q&A và phải giữ phiếu hiện tại khi chỉ trả lời.
5. AiClient lấy intents_enabled từ handler đã đăng ký, thêm unknown; không tự bật Q&A khi chưa có handler/client answer/model tương ứng.
6. Kiểm registry trùng/không biết intent, handler không có phiếu, danh sách intent gửi AI; chạy toàn bộ BE, kiểm cấu trúc, FE và script liên quan. Build/khởi động kiểm thử cổng riêng, không dừng IntelliJ.

Không đổi endpoint/JSON/DB, không tạo multi-tenant, tool engine, provider hoặc thư mục nghiệp vụ chưa triển khai. Làm trên main, checkpoint trước refactor là 0d9a1dd. Không tự commit/push bản mới nếu chưa được yêu cầu.
