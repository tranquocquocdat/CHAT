# Model Chat → Azure AI

Azure là mặc định; vẫn có thể chọn Ollama qua cấu hình provider. Với Azure,
text và ảnh mới đi qua `/internal/ai/v1/understand` một lần. `UnderstandRequestMapper`
dựng request stateless; `AiClient`/`UnderstandModel` xử lý HTTP, timeout và kiểm
schema. ACTION chỉnh form, replay và GET lịch sử không gọi AI.

Request chứa `schema_version`, `request_id`, `turn_id`, `language`,
`intents_enabled:[transfer.domestic,mobile.topup,unknown]`, `message`, `task_state`
và `history`. `message.image` chỉ chứa `image_id`, `media_type`, `data_base64`.
Không có QR cục bộ trong request. task_state chứa loại/version/status phiếu,
phase suy ra từ status, trạng thái field, missing và câu hỏi trước. Không có
giá trị field, customer context, danh bạ, JWT, tài khoản nguồn hoặc số dư.

Response giữ intent/relation/change_type và các mảng candidate `{value,evidence,from}`.
STK/SĐT là chuỗi; tiền VND là số nguyên. Text evidence kiểm với tin khách;
image evidence kiểm với description khi `image.status="OK"`. Chuẩn hóa giá trị
được kiểm với evidence trước khi dùng. Tên người nhận chính thức do banking
lookup cung cấp.

Azure còn trả extension ảnh đã xác minh trực tiếp ngày 26/11/2026:

```json
{"image":{"status":"OK","description":"...","image_id":"...","qr_status":"qr_decoded","qr_transfer":{"bank_bin":"970436","account_no":"0123456789","amount":500000,"reference":"TIEN CHO","bank_code_hint":null}}}
```

Chat bind `qr_transfer` thành DTO có kiểu và kiểm dữ liệu trước khi lookup/lập
phiếu. `bank_bin`, `account_no`, `amount`, `reference` có thể null khi upstream
không xác định được. Chỉ dùng QR result khi image OK và qr_status là qr_decoded.
`fields` có thể rỗng dù QR đủ thông tin; không yêu cầu AI nhân đôi QR thành
candidates. Ảnh không có QR có qr_transfer null và dùng candidates từ OCR.

Chat không có decoder QR, OCR cục bộ hoặc nhánh dựng phiếu dự phòng khi AI lỗi.
Lỗi AI giữ phiếu cũ nhất quán và phản hồi thông báo lỗi phù hợp. Upstream có thể
trả metadata/envelope mở rộng; local integration subset nằm tại
[AI OpenAPI](../contracts/ai-service.openapi.json), không tự nhận là schema sinh
chính thức từ upstream.

`TransferAiFields` và `TopupAiFields` chọn field đúng intent trước khi processor
kiểm chứng. `TransferDraft`/`MobileTopupDraft` giữ nghiệp vụ; public message có
`text` và `draft` object/null. Dữ liệu JSON cũ được đọc/chuẩn hóa tại persistence
boundary, không viết lại lịch sử chỉ để đổi response.

Fixture tại `contracts/fixtures/understand/` dùng cho kiểm thử Java; không có AI
mock lúc chạy. Các mẫu image QR/OCR chứa PNG thật từ repo. Xem
[AI Postman](../postman/AI-AZURE.md) để kiểm trực tiếp Azure. `/answer` và
`/summarize` chỉ có trong công cụ AI riêng, chưa được runtime Chat gọi.
