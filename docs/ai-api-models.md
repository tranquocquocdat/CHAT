# Model Chat → Azure AI

Sau deserialize, các chỗ dùng response đều lấy dữ liệu qua
`client/ai/mapper/AiResponseMapper`: control (intent/enum/an toàn/ảnh),
transfer/topup (candidate), QR, bank resolution, nhận biết dữ liệu và chuẩn hóa
giá trị. Resolver quyết định action; processor đối chiếu banking/Name Inquiry,
điền form và kiểm policy. Mapper không gọi dịch vụ hoặc cập nhật phiếu.
Các field contract chưa dùng vẫn không được tự bật trong lần gom mapper này.

Nhánh main chỉ dùng Azure. Với Azure,
text và ảnh mới đi qua `/internal/ai/v1/understand` một lần. `UnderstandRequestMapper`
dựng request stateless; `AiClient`/`AiHttpClient` xử lý HTTP, timeout và kiểm
request_id. API typed sửa phiếu, replay và GET lịch sử không gọi AI.

Request chứa `schema_version`, `request_id`, `turn_id`, `language`,
`intents_enabled:[transfer.domestic,mobile.topup,unknown]`, `message`, `task_state`
và `history`. `message.image` chỉ chứa `image_id`, `media_type`, `data_base64`.
Không có QR cục bộ trong request. task_state chứa loại/version/status phiếu,
phase suy ra từ status, trạng thái field, missing và câu hỏi trước. Không có
giá trị field, customer context, danh bạ, JWT, tài khoản nguồn hoặc số dư.

Response giữ intent/relation/change_type và các mảng candidate `{value,evidence,from}`.
STK/SĐT là chuỗi; tiền VND là số nguyên. Chat kiểm cấu trúc, kiểu dữ liệu,
trường bắt buộc và request_id tại HTTP boundary; lấy candidate typed của đúng
intent để điền form. Không phân tích lại evidence bằng bộ quy tắc riêng.
Tên người nhận chính thức do Name Inquiry cung cấp.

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
kiểm chứng. `TransferDraftState`/`TopupDraftState` giữ nghiệp vụ; public message có
`text` và `draft` object/null. Dữ liệu JSON cũ được đọc/chuẩn hóa tại persistence
boundary, không viết lại lịch sử chỉ để đổi response.

Fixture tại `contracts/fixtures/understand/` dùng cho kiểm thử Java; không có AI
mock lúc chạy. Các mẫu image QR/OCR chứa PNG thật từ repo. Xem
[AI Postman](../postman/AI-AZURE.md) để kiểm trực tiếp Azure. `/answer` và
`/summarize` chỉ có trong công cụ AI riêng, chưa được runtime Chat gọi.
