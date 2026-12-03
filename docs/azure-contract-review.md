# Đối chiếu contract AI Azure — 03/12/2026

Nguồn đọc qua MCP:

- [Danh sách API – AI Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2524020838): căn cứ luồng ảnh gốc/QR và nạp điện thoại hiện hành.
- [Đặc tả thiết kế SERVICE AI](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624558): còn mô tả Chat tự giải mã QR, khác trang API mới.

Kết luận: khớp hợp đồng HTTP và phần dữ liệu phục vụ happy case hiện tại;
chưa hỗ trợ toàn bộ tính năng trong contract chung của AI.

| Nội dung | Code hiện tại |
|---|---|
| POST `/internal/ai/v1/understand` | Khớp, mỗi TEXT/IMAGE một lời gọi |
| Content-Type, X-Internal-Key, X-Request-Id | Khớp; request ID header bằng body; không gửi token/customerId |
| Timeout Chat 17 giây | Khớp mặc định, cấu hình qua AI_TIMEOUT_MS |
| schema_version, request_id, turn_id, language, intents_enabled, message | Khớp; ngôn ngữ lấy từ header Mobile |
| Ảnh gốc image_id/media_type/data_base64; text rỗng khi chỉ có ảnh | Khớp; không tự giải QR/fallback |
| intent/relation/change_type, fields, safety, meta, image.qr_transfer | Đã có model typed và map sang hai nghiệp vụ |
| task_state fields.state/missing/last_question | Gửi ngữ cảnh tối giản; chưa gửi đủ value/options/image_descriptions |
| history | Gửi history rỗng; lịch sử vẫn lưu tại Chat, chưa gửi cửa sổ hội thoại sang AI |
| bank_resolutions | Chưa map. Chat hiện dùng fields.bank hoặc QR BIN để tra directory cục bộ; chưa dùng directory_version/bằng chứng phân giải mới |
| source_account, amount_ref, option_choice, objection, customer_context | Chưa xử lý theo AI; chọn tài khoản/sửa phiếu đi API typed tại Chat |
| message.images nhiều ảnh | Chưa hỗ trợ; Mobile hiện gửi một ảnh/lượt |
| traceparent | Chưa truyền W3C trace context; đang có request_id và turn_id |
| /answer, /summarize, FAQ/handoff/account inquiry | Ngoài phạm vi hai nghiệp vụ hiện tại |
| Kiểm chứng evidence tại Chat | Đã bỏ theo yêu cầu chủ dự án tin tưởng upstream ngày 02/12; khác hướng dẫn trong tài liệu AI |

Rà soát field bắt buộc/null theo API AI phiên bản 9: xem [ma trận validation](ai-field-validation.md). Model đã tách request/response và component; kiểm Bean Validation khi gửi/nhận. Đây là kiểm cấu trúc, không khôi phục kiểm bằng chứng nghiệp vụ.

Không tự khôi phục bước kiểm evidence, đếm ảnh lỗi hoặc kho ảnh chỉ vì tài liệu cũ
còn mô tả: đây là các lựa chọn tinh gọn đã chốt. Với ảnh NOT_A_DOCUMENT có text,
code hiện hỏi gửi lại ảnh; chưa dùng riêng phần text như nhánh đầy đủ của tài liệu.

`main` chỉ dùng Azure. Phiên bản hỗ trợ local model được giữ tại nhánh
`feature/ollama-support`, commit `56023c9`. Không đổi base URL/key sang SIT tự động;
chọn môi trường bằng AI_BASE_URL và AI_INTERNAL_KEY trong file riêng/biến môi trường.
