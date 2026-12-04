# Bắt buộc và null trong payload AI

Đối chiếu [API AI Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2524020838), phiên bản 9, ngày 03/12/2026. Trang API mới được ưu tiên hơn trang thiết kế cũ về luồng ảnh/QR.

Phạm vi code đang dùng là `/internal/ai/v1/understand` cho chuyển tiền và nạp điện thoại. Không coi subset trong `contracts/ai-service.openapi.json` là toàn bộ OpenAPI upstream.

`@NotNull`/`@NotBlank` đánh dấu bắt buộc; `@Nullable` biểu diễn giá trị có thể vắng trong model Java; `@Valid` kiểm object con. Optional không tự đồng nghĩa với chấp nhận JSON null: các object request tùy chọn được bỏ khỏi JSON khi null bằng NON_NULL; các field được contract cho phép null vẫn có thể gửi null.

## Request

| Field | Bắt buộc / null | Kiểm tra |
|---|---|---|
| schema_version | Có giá trị khi Chat dựng request; upstream mặc định 1 nếu không gửi | Chỉ nhận 1 |
| request_id, turn_id | Bắt buộc, không null/trắng | Không ép UUID; đây là ID truy vết của AI |
| intents_enabled | Bắt buộc, không rỗng | Danh sách intent được Chat bật |
| message | Bắt buộc | Text không trắng hoặc một ảnh mới |
| message.text | Chat luôn gửi string | Có thể rỗng khi có ảnh; không gửi null |
| message.image | Tùy chọn/null | Khi có ảnh, kiểm object lồng |
| image.image_id, media_type, data_base64 | Bắt buộc khi có ảnh | Không null/trắng |
| language | Tùy chọn/null | vi hoặc en khi có giá trị |
| task_state | Tùy chọn/null | Không có phiếu thì không gửi |
| task_state.task_type, status, phase | Bắt buộc khi có task_state | Không null/trắng |
| task_state.draft_version | Bắt buộc khi có task_state | Số nguyên >= 1 |
| task_state.fields, missing, last_question | Tùy chọn | Khi null thì bỏ field/object tương ứng; không bắt buộc mọi ô nghiệp vụ đã có giá trị |
| fields.bank/account_no/amount/reference/phone_number | Tùy chọn | Chỉ gửi trạng thái ô; khi có object thì state bắt buộc |
| last_question.asked_fields, text, options | Bắt buộc khi gửi last_question | Mảng có thể rỗng; text có thể rỗng |
| options[].index, label, ref | Bắt buộc khi có phần tử | index >= 1; label/ref không null |
| history | Tùy chọn | Null trong Java thì bỏ khỏi request |
| history.summary, turns | Tùy chọn | Summary có thể null theo upstream; null trong model hiện được bỏ khỏi JSON, turns có thể rỗng |
| turns[].role | Bắt buộc khi có lượt | user hoặc assistant |
| turns[].text/image_id/draft_summary | Tùy chọn | Null trong model thì bỏ field |

## Response

| Field | Bắt buộc / null | Kiểm tra |
|---|---|---|
| schema_version | Bắt buộc, không null | JSON số nguyên và bằng 1; dùng Integer để phát hiện thiếu field |
| request_id | Bắt buộc | Không trắng, khớp request đã gửi |
| intent | Bắt buộc | Thuộc intents_enabled của request |
| relation | Bắt buộc | new / continue / other |
| change_type | Bắt buộc | fill / correction / new_recipient / cancel / none |
| language | Bắt buộc | vi / en |
| meta | Bắt buộc | Kiểm object con |
| meta.prompt_version | Bắt buộc | Không null/trắng |
| fields | Có thể vắng hoặc rỗng | Model chuẩn hóa vắng/null thành object rỗng; đây là tương thích khi đọc, không yêu cầu upstream phải gửi null |
| fields.* | Có thể vắng hoặc [] | Model chuẩn hóa danh sách vắng/null thành []; chỉ kiểm các field intent đang dùng |
| candidate.value/evidence/from | Bắt buộc khi có ứng viên | value không null; evidence không rỗng; from là text/image; amount dương |
| safety | Có thể vắng/null | Không có cảnh báo mặc định; location có thể null hoặc text/image |
| image | Có thể vắng/null | Không có ảnh mới thì không bắt buộc |
| image.status | Bắt buộc khi có image | OK / TIMEOUT / ERROR / NOT_A_DOCUMENT |
| image.description | Có thể null | Không ép có mô tả khi AI chưa đọc được |
| image.qr_status, qr_transfer | Tùy chọn/null | Không áp enum QR cũ vì tài liệu mới và payload quan sát có biến thể |
| qr_transfer.bank_bin/account_no/amount/reference | Có thể vắng/null ở projection hiện hành | Amount nếu có phải dương. Chat vẫn cần đủ ngân hàng/STK hợp lệ và tên chính thức trước khi bàn giao |
| bank_resolutions | Tùy chọn; vắng/null thành danh sách rỗng | Mỗi phần tử là DTO typed; chỉ một kết quả resolved được dùng để điền ngân hàng |
| bank_resolutions[].bankCode | Có thể null khi chưa phân giải được | Khi có giá trị phải là NAPAS 6 số; tra đúng bankNapasCode để lấy mã ngân hàng SacomPay |
| bank_resolutions[].account_no | Có thể null | Khi có phải khớp tài khoản đang xử lý; không tự đổi tài khoản từ metadata |
| bank_resolutions[].directory_version, evidence | Metadata tùy chọn | Không dùng làm fallback khi phân giải thất bại |

Validation được chạy trước khi gửi HTTP và sau khi bind response, không chỉ thêm annotation. Request dựng sai không được gửi; response thiếu field bắt buộc được phân loại `AI_OUTPUT_INVALID`, phiếu không bị cập nhật từ dữ liệu lỗi. Không ghi payload/base64 hoặc nội dung vi phạm vào lỗi/log.

Mapper riêng cho response AI tắt ép kiểu scalar và số thập phân thành số nguyên: không tự đổi chuỗi tiền thành số hoặc STK dạng số thành chuỗi. Cấu hình JSON Mobile/DB không bị thay đổi.

Không khôi phục bước đối chiếu evidence với text/OCR đã được bỏ theo yêu cầu tinh gọn. Validation ở đây kiểm cấu trúc và dữ liệu bắt buộc, không phê duyệt giao dịch.

## Điểm chưa phủ toàn bộ contract upstream

Các phần `image.image_id`, `images[]`, `secondary`, tham chiếu tài khoản/ứng viên, metadata chi tiết và các API `/answer`, `/summarize` chưa được model hóa đầy đủ trong flow hiện hành. Trường mở rộng response vẫn được bỏ qua bằng `@JsonIgnoreProperties(ignoreUnknown=true)`. Không gắn constraint bắt buộc cho các phần chưa sử dụng và không tuyên bố đã tích hợp toàn bộ API AI.
