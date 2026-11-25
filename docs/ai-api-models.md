# Model và luồng Chat → AI

Runtime chỉ gọi `/internal/ai/v1/understand` khi chọn Azure. Ollama local nhận cùng
ngữ cảnh nghiệp vụ qua adapter `/api/chat`. Cấu hình Azure mặc định và Ollama nằm
trong [application.yml](../chat-service/src/main/resources/application.yml), xem
[hướng dẫn provider](ai-providers.md).

## Luồng có kiểu dữ liệu

```text
JSON khách → InboundMessage(MessageRequest, payloadHash)
           → ChatService → ChatTurnProcessor
           → UnderstandRequest → UnderstandResponse
           → kiểm evidence + lookup + policy
           → TransferDraft hoặc MobileTopupDraft
           → ProcessedTurn → lưu DB → SendResponse cho FE
```

`MessageRequest` chứa text, ảnh hoặc action; các cấu trúc lồng nhau đều có record.
Hash được tính trên JSON gốc tại đầu vào để giữ nguyên ý nghĩa retry của dữ liệu
cũ, trước khi áp dụng default/null của DTO. JSON tree không truyền vào domain.

## Request AI

File `ai/dto/UnderstandRequest.java`:

- Envelope: phiên bản schema, request/turn ID, ngôn ngữ, intents được bật.
- `Message`: text và ảnh tùy chọn.
- `Image`: image ID, media type, base64 và QR đã được Chat giải mã.
- `TaskState`: loại phiếu, version/status/phase, các ô còn thiếu, trạng thái field,
  câu hỏi trước. Không gửi số tài khoản nguồn, số dư, danh bạ hay JWT.
- `History`: summary/turns theo contract; demo không gửi lịch sử riêng tư.

`AiClient` dựng record trực tiếp. Không dựng map trung gian rồi convert lại sang
DTO. Mọi ảnh hợp lệ đều thử gọi AI một lần; chỉ QR đã kiểm chứng mới dùng để
fallback sau lỗi AI.

## Response AI

File `ai/dto/UnderstandResponse.java`:

- Envelope giữ intent, relation, change_type, safety, image, objection, secondary
  và meta theo contract.
- `CandidateFields` có các field cố định: bank, accountNo, phoneNumber, amount,
  reference, recipientNameOnImage; JSON vẫn dùng tên snake_case của AI.
- `Candidate<String>` dùng cho chuỗi; `Candidate<Long>` dùng cho tiền VND.
  Mỗi ứng viên giữ nguyên evidence và nguồn text/image.

Adapter kiểm JSON thô trước khi bind DTO: không chấp nhận số tiền dạng chuỗi,
số thập phân/overflow, STK/SĐT dạng số hoặc evidence không đúng kiểu. Field không
thuộc intent hiện tại được loại tại đúng boundary như trước. Chat tiếp tục kiểm
bằng chứng, đối sánh danh bạ và lookup tên chính thức trước khi điền phiếu.

Spring AI vẫn dùng `Model<UnderstandModel.Request, UnderstandModel.Response>`.
Các wrapper này chỉ kết nối với thư viện; body HTTP chính là UnderstandRequest,
không thêm một lớp `input` trên wire. Không dùng ChatClient, RAG hoặc chat memory.

## Phiếu và response FE

`TransferDraft` và `MobileTopupDraft` giữ dữ liệu nghiệp vụ thật, không bọc map.
`TaskDraft` cung cấp các thao tác chung cần cho lưu DB; `DraftProgress` giữ phần
trạng thái cần để hỏi tiếp, kiểm lỗi và xử lý lựa chọn. Lựa chọn ứng viên và danh
sách chọn người nhận được giữ vì chúng là một phần của flow nhiều lượt.

`ChatBlock` có các record text, notice, transfer_draft, topup_draft, option_list và
amount_suggestions. Các public draft view chỉ có các field FE cần; không dựng
payload dư rồi chạy whitelist đệ quy để xóa lại. Mỗi nơi biến đổi có một vai trò:
AI wire → kiểm chứng nghiệp vụ; domain → snapshot FE; JSON DB cũ → typed state.

DB vẫn bốn bảng/JPA/Liquibase. `StoredChatJson` đọc dữ liệu cũ một lần ở boundary,
bỏ field/block đã ngừng dùng và giữ snapshot/replay gốc trên DB. Không có migration
xóa hoặc viết lại lịch sử chỉ để refactor Java.

## Phạm vi để sau

`/internal/ai/v1/answer` và `/internal/ai/v1/summarize` thuộc các mốc sau. Các DTO
và metadata map chưa có đường chạy của hai API này đã được bỏ khỏi demo hiện tại;
khi triển khai sẽ bổ sung theo contract được xác minh ở thời điểm đó.