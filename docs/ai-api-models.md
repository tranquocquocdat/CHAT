# Danh mục API và model Chat → AI

Đối chiếu đặc tả AI Confluence [page2500624558 v6](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624558), mục3/4/6/7. Code hiện gọi **một API understand**. Hai API answer/summarize đã có DTO theo tài liệu, chưa có HTTP client, Spring AI bean hoặc route mock và chưa được gọi trong demo. Local OpenAPI chỉ đặc tả understand; cần kiểm hợp đồng remote trước khi kích hoạt hai API còn lại.

## 1. Toàn bộ API AI được mô tả

| Method / endpoint | Mục đích | Model body request | Model body response | Trạng thái code |
| --- | --- | --- | --- | --- |
| `POST /internal/ai/v1/understand` | Hiểu ý định, quan hệ với phiếu, ứng viên dữ liệu, ảnh/an toàn/phản đối | `UnderstandModel.Payload` | `UnderstandResponse` | Đang gọi qua Spring AI Generic Model |
| `POST /internal/ai/v1/answer` | Soạn câu trả lời dựa trên passages do Chat cấp | `AnswerModels.Request` | `AnswerModels.Response` | Có DTO; chưa gọi HTTP |
| `POST /internal/ai/v1/summarize` | Tóm tắt lịch sử hoặc nội dung bàn giao nhân viên | `SummarizeModels.Request` | `SummarizeModels.Response` | Có DTO; chưa gọi HTTP |

Các API dùng HTTP JSON và header nội bộ theo contract. Key nằm trong cấu hình server, không nằm trong model body. Đây là endpoint AI phụ thuộc, không phải REST controller mới của Chat Service.

## 2. Understand — model đang sử dụng

Files: [UnderstandModel.java](../chat-service/src/main/java/vn/sacompay/chat/ai/UnderstandModel.java) (adapter/request) và [UnderstandResponse.java](../chat-service/src/main/java/vn/sacompay/chat/ai/dto/UnderstandResponse.java) (response dùng chung). Đây là subset đã có contract local và được chạy trong demo.

| Record | Field và kiểu |
| --- | --- |
| `Payload` | `schema_version: int`, `request_id: String`, `turn_id: String`, `language: String`, `intents_enabled: List<String>`, `message: Message`, `task_state: Map<String,Object>`, `history: History` |
| `Message` | `text: String`, `image: Map<String,Object>` |
| `History` | `summary: String`, `turns: List<Map<String,Object>>` |
| `UnderstandResponse` | `schema_version: int`, `request_id`, `intent`, `relation`, `change_type`, `language`: String; `fields: Map<String,List<Candidate>>`, `safety: Safety`, `image: Image`, `meta: Meta`, `objection: Objection` |
| `Candidate` | `value: Object` (chuỗi hoặc số theo field), `evidence: String`, `from: String` (`text`/`image`) |
| `Safety` | `prompt_attack: boolean`, `location: String` |
| `Image` | `status: String`, `description: String` |
| `Meta` | `prompt_version: String` |
| `Objection` | `field: String`, `claim: String`, `evidence: String` |

Các model nội bộ bọc Spring AI trong cùng file:

- `Request(Payload input)` implements `ModelRequest`; HTTP gửi **Payload nguyên văn**, không gửi thêm lớp `{input: ...}`.
- `Result(UnderstandResponse output)` implements `ModelResult`.
- `Response(Result result)` implements `ModelResponse`; HTTP response được đọc thành UnderstandResponse trước khi bọc.
- `Metadata` cung cấp prompt_version cho Spring AI; `Failure` là exception nội bộ.
- `AiClient.Answer(UnderstandResponse body, String error)` là kết quả adapter cho Chat, không phải body wire của AI.

`task_state`, image và history hiện còn các cấu trúc Map theo subset cũ; danh mục này không tuyên bố đã chuyển mọi cấu trúc con của understand sang record. Các field đầy đủ ở upstream như secondary/references không thuộc DTO demo đang sử dụng. Request context và response nghiệp vụ vẫn được kiểm theo contract local; Chat kiểm evidence, lookup, policy và dựng blocks cho UI.

### Một DTO dùng trực tiếp cho AI và Chat

File: [UnderstandResponse.java](../chat-service/src/main/java/vn/sacompay/chat/ai/dto/UnderstandResponse.java).

```text
AI JSON → UnderstandResponse → kiểm chứng/lookup → phiếu → response FE
```

DTO có cùng tên field và cấu trúc với response AI: `schema_version`, `request_id`,
`intent`, `relation`, `change_type`, `language`, `fields`, `safety`, `image`, `meta`,
`objection`. Các record con `Candidate`, `Safety`, `Image`, `Meta`, `Objection` nằm
trong cùng file. Không đổi snake_case sang camelCase, không flatten `meta`.

Spring AI adapter deserialize JSON trực tiếp thành `UnderstandResponse`;
`AiClient.Answer.body()` và `TransferProcessor` dùng cùng DTO đó, không qua mapper
hoặc model trung gian. `TransferUnderstanding` và `AiUnderstandingMapper` đã bỏ.
DTO độc lập với Spring AI và JPA entity.

Mọi lượt IMAGE được chấp nhận đều gọi `/understand`, bao gồm VietQR không kèm text.
Chat kiểm chứng QR cục bộ, gửi ảnh và QR đã giải mã trong cùng request AI. Nếu AI
lỗi, chỉ QR đã xác minh mới được dùng để fallback; không có nhánh bỏ qua AI cho QR.

Từ 24/11/2026, runtime chỉ gọi Azure AI, không còn server/chế độ AI mock. Key là
`AI_INTERNAL_KEY` bắt buộc, lấy từ môi trường hoặc file riêng không commit.
`message.text` luôn là chuỗi: ảnh không kèm lời nhắn gửi `""`, vì Azure từ chối
`null` với HTTP 400. Stub HTTP trong Java tests chỉ phục vụ kiểm thử độc lập.

Chat vẫn kiểm evidence và chuẩn hóa ứng viên trước khi điền phiếu: `bank` đi tới
`target_bank`, `account_no` tới `target_account`, `amount` tới `amount`, `reference`
tới `transfer_content`. Tên người nhận lấy từ lookup. STK giữ dạng chuỗi; số tiền
chuyển sang long chính xác, không làm tròn. `fields` và danh sách ứng viên được sao
chép bất biến; lọc ứng viên bằng `withFields` tạo DTO mới, không sửa response gốc.

`TransferDraft` cung cấp phương thức định kiểu cho dữ liệu phiếu, sử dụng trực tiếp
document JSON hiện có. Không có thêm mapper AI hoặc bước serialize/deserialize
JSON để sao chép phiếu. Metadata workflow và dữ liệu cũ được giữ nguyên. Candidate
verification nằm ở `CandidateVerifier`; action xử lý riêng trong `processAction`.
FE chỉ dùng contract `/messages` (POST/GET); nhánh DTO `/messages/v2` đã bỏ.

## 3. Answer — DTO đã bổ sung

File: [AnswerModels.java](../chat-service/src/main/java/vn/sacompay/chat/ai/dto/AnswerModels.java).

| Record | Field và kiểu |
| --- | --- |
| `Request` | `schema_version: Integer`, `request_id`, `turn_id`, `question`: String; `passages: List<Passage>`, `history: List<HistoryTurn>`, `language: String` |
| `Passage` | `passage_id: String`, `title: String`, `heading: String`, `text: String` |
| `HistoryTurn` | `role: String`, `text: String` |
| `Response` | `grounded: boolean`, `answer: String`, `used_passage_ids: List<String>`, `meta: AiResponseMeta` |

Theo tài liệu: request_id/question/passages bắt buộc; question1–1000 ký tự, passages1–32 đoạn, passage_id1–120 ký tự và không trùng, text1–4000 ký tự; history tối đa6 lượt. schema_version bỏ qua hoặc1; language vi/en khi cung cấp. DTO là mô hình dữ liệu, chưa triển khai validator/transport cho các ràng buộc này. Các giá trị request null được bỏ khỏi JSON khi dùng Jackson.

Trước khi dùng câu trả lời, Chat còn phải kiểm `grounded`, used_passage_ids thuộc request, trích dẫn hợp lệ và mọi số liệu có căn cứ. Các bước tìm kiếm, kiểm số liệu và hiển thị FAQ chưa được bật bởi việc thêm DTO.

## 4. Summarize — DTO đã bổ sung

File: [SummarizeModels.java](../chat-service/src/main/java/vn/sacompay/chat/ai/dto/SummarizeModels.java).

| Record | Field và kiểu |
| --- | --- |
| `Request` | `request_id: String`, `purpose: String`, `turns: List<Turn>`, `previous_summary: String` |
| `Turn` | `role: String`, `text: String`, `image_id: String`, `draft_summary: String` |
| `Response` | `summary: String`, `meta: AiResponseMeta` |

purpose là `history` hoặc `handoff`; turns ít nhất1 lượt, role user/assistant. Turn dùng cùng dạng history.turns trong đặc tả. Không thêm schema_version/language vào request này vì bảng7.1 chưa xác định các field đó. Hình dạng DTO theo tài liệu phải được đối chiếu schema remote trước khi nối HTTP.

## 5. Model dùng chung đã bổ sung

| File / record | Field và kiểu |
| --- | --- |
| [AiResponseMeta](../chat-service/src/main/java/vn/sacompay/chat/ai/dto/AiResponseMeta.java) | `prompt_version: String`, `prompts: Map<String,String>`, `models: Map<String,String>`, `latency_ms: Map<String,Long>`, `tokens: Tokens`, `cost_usd: BigDecimal` |
| `AiResponseMeta.Tokens` | `input: Long`, `output: Long` |
| [AiErrorResponse](../chat-service/src/main/java/vn/sacompay/chat/ai/dto/AiErrorResponse.java) | `error: Error` |
| `AiErrorResponse.Error` | `code: String`, `message: String`, `retryable: boolean`, `request_id: String` |

Các Map trong metadata là dictionary có key do AI định nghĩa (vai trò model, tên prompt, nhóm latency). BigDecimal giữ chính xác cost_usd. Response DTO bỏ qua trường mở rộng khi đọc bằng Jackson; các record dùng kiểu Java thông thường. Gson codec chưa được bật và chưa được kiểm thử trong thay đổi này.

Error envelope là `{ "error": { "code", "message", "retryable", "request_id" } }`. Mã lỗi theo tài liệu:400 AI_BAD_REQUEST,401 AI_UNAUTHORIZED,413 AI_IMAGE_TOO_LARGE,422 AI_OUTPUT_INVALID,429 AI_RATE_LIMITED,503 AI_UNAVAILABLE,504 AI_TIMEOUT. Adapter understand hiện vẫn xử lý HTTP status theo logic sẵn có; việc thêm AiErrorResponse không đổi mapping đó.
