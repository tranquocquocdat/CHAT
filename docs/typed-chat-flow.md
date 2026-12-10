# Luồng chat tối giản

Hai nghiệp vụ hiện có: chuyển tiền và nạp điện thoại. Chat nhận text/ảnh, bổ sung
thông tin, sửa phiếu, lưu lịch sử/retry và đồng bộ kết quả từ dịch vụ giao dịch.
Chat không thực thi giao dịch hoặc MFA.

## Đọc source theo thứ tự

1. `api/advice/ChatRequestBodyAdvice` kiểm kiểu request và tính hash payload
   gốc. Model OpenAPI sinh annotation để kiểm UUID, độ dài, định dạng STK và khoảng
   số tiền tại HTTP boundary. `MessageValidator` chỉ kiểm quan hệ TEXT/IMAGE,
   tính năng ảnh và file ảnh thực tế. `DraftActions` kiểm phiếu sửa không rỗng,
   trường đúng nghiệp vụ, chuỗi trắng và chuẩn hóa SĐT.
2. `service/ChatService` kiểm chủ phiên, replay và đầu vào gửi tin; gọi
   `ChatRepository.start`, chạy upload nền song song AI chỉ với IMAGE, join,
   rồi `ChatRepository.finish`. Ghi file và gọi AI đều ngoài transaction DB.
3. `orchestrator/ConversationOrchestrator` gọi AI một lần cho TEXT/IMAGE; chọn handler
   theo `intent` qua bảng tra chỉ đọc được lập một lần lúc khởi động, không duyệt
   danh sách mỗi lượt. `ConversationDecisionResolver` quyết định tạo/sửa/hủy/giữ từ
   response AI và phiếu còn mở trong DB. Hai business handler tạo/sửa;
   `DraftLifecycleHandler` giữ/hủy. [Bảng decision đầy đủ](conversation-decisions.md).
   Sửa form/lựa chọn typed đi qua `DraftEditService` bằng PATCH,
   gọi processor.edit trực tiếp và không gọi AI.
4. `client/ai/mapper/UnderstandRequestMapper` dựng request từ tin và phiếu hiện tại.
   `AiClient` gọi `AiHttpClient` dùng Spring `RestClient`: `.body(request)` gửi
   `UnderstandRequest`, `.bodyTo(UnderstandResponse.class)` nhận DTO sau khi phân
   loại HTTP status. Client giữ
   header/key, timeout kết nối/đọc, mã lỗi và kiểm request_id. JSON converter riêng
   giữ kiểm kiểu/trường bắt buộc và bỏ field ngoài intent, không đổi ObjectMapper
   dùng chung. `task_state` giữ nguyên, `history` gửi rỗng.
5. `client/ai/mapper/AiResponseMapper` tập trung phần đọc/chuyển đổi response AI:
   `control` trả intent/enum/safety/trạng thái ảnh; `transfer/topup` lấy candidate
   theo nghiệp vụ; `qr/bankResolutions` lấy dữ liệu ảnh/ngân hàng;
   `recipientUnspecified/hasNewData` nhận biết dữ liệu có mặt;
   `account/amount/phone/reference` chọn giá trị duy nhất và chuẩn hóa.
   Nhiều giá trị khác nhau vẫn cần khách làm rõ. Không còn AiIntentMapper hoặc
   CandidateValues riêng.
6. `TransferProcessor` hoặc `TopupProcessor` nhận previous=null để tạo mới,
   hoặc nhận phiếu hiện tại để cập nhật; không tự quyết định relation/change_type.
   TransferDraftUpdater ghép dữ liệu AI vào phiếu chuyển tiền. Processor đối chiếu
   banking/catalog, dùng form xác định ô thiếu và quyết định trạng thái; câu hỏi
   được soạn bởi TransferReplyComposer hoặc TopupReplyComposer qua MessageService.
   Thông báo vi phạm số dư/hạn mức vẫn được processor ưu tiên trước câu hỏi.
7. `ProcessedTurn` chỉ có draft, text và cờ đóng phiếu cũ. Repository lưu tin,
   draft, replay rồi trả `SendResponse(chatId,messages)`.

## Đọc DB và đồng bộ kết quả

- `ChatRepository` kiểm chủ phiên/trạng thái phiên trước; chỉ gọi `activeDraft`
  cho `start`, `finish`, `startEdit`. Bước kiểm phiên của lịch sử/replay không
  tải phiếu hiện tại. `ChatMapper` đọc trực tiếp snapshot đã lưu thành response
  OpenAPI; không hỗ trợ JSON cũ chỉ có tham chiếu hoặc cấu trúc blocks.
- `TransactionResultService` đọc snapshot đúng `draftId`/`executedVersion` từ lịch
  sử trước khi gọi dịch vụ giao dịch. Snapshot lưu trong lịch sử không bị sửa;
  DTO này chỉ dùng nội bộ trong cùng lời gọi, không lấy từ Mobile hoặc sửa nội dung.
- `commitResult` nhận lại snapshot đã đọc, khóa phiên rồi kiểm chủ phiên,
  version/trạng thái snapshot, quyền sở hữu/loại phiếu, dữ liệu giao dịch đã xác minh,
  trạng thái cuối, lượt đang xử lý và điều kiện cập nhật version. Không quét lại
  lịch sử trong transaction. Replay và chống gắn trùng transaction giữ nguyên.
- `ChatMapper.fromSnapshot` chuyển snapshot về dữ liệu phiếu;
  `ChatMapper.transaction` dựng receipt và chuẩn hóa thời gian về UTC.
  Kết quả đến muộn vẫn dùng phiên bản đã thực thi và giữ phiếu mới đang mở.

```mermaid
flowchart LR
  A[TEXT / IMAGE] --> B[UnderstandRequestMapper]
  B --> C[AI Azure]
  C --> D[UnderstandResponse]
  D --> E[AiResponseMapper]
  E --> F[TransferProcessor / TopupProcessor]
  G[PATCH: DraftEditService] --> F
  F --> H[DraftState: ô thiếu + kiểm dữ liệu]
  H --> I[DraftView + text]
  I --> J[JPA: lưu tin / phiếu / replay]
  J --> K[FE append messages]
```

## Hai form và nguồn dữ liệu

Trạng thái AI dùng để điều phối (DTO giữ nguyên chuỗi JSON; code chuyển sang enum):

| Field AI | Enum | Giá trị và ý nghĩa |
| --- | --- | --- |
| relation | AiRelation | NEW: yêu cầu mới; CONTINUE: tiếp tục; OTHER: khác ngữ cảnh phiếu |
| change_type | AiChangeType | FILL: bổ sung; CORRECTION: sửa; NEW_RECIPIENT: đổi người nhận; CANCEL: hủy; NONE: không thay đổi |
| image.status | AiImageStatus | OK: đọc được; TIMEOUT: quá hạn; ERROR: lỗi; NOT_A_DOCUMENT: không phải tài liệu phù hợp |

JSON AI vẫn dùng `new/continue/other`, `fill/correction/new_recipient/cancel/none`
và trạng thái ảnh chữ hoa. Đây là các tín hiệu phân tích, khác với status phiếu
trong DB. Intent chọn handler, relation/change_type quyết định giữ/hủy/đổi phiếu.
Handler xác định nghiệp vụ và dữ liệu cần bổ sung; FILL/CORRECTION/NEW_RECIPIENT
tiếp tục đi qua processor hiện có. Không thêm nhánh suy luận riêng.

| Intent | DTO AI | Form và dữ liệu chính |
| --- | --- | --- |
| transfer.domestic | TransferAiFields: bank, accountNo, amount, reference | TransferDraftState: nguồn, ngân hàng, STK, tên chính thức, tiền, nội dung |
| mobile.topup | TopupAiFields: phoneNumber, amount | TopupDraftState: nguồn, SĐT, nhà mạng, mệnh giá, phí, tổng tiền |

AI cung cấp intent, relation/change_type và ứng viên có value/evidence/from.
Với ảnh QR, Azure còn trả `image.qr_transfer` gồm bank_bin, account_no, amount,
reference. Chat gửi ảnh gốc, không tự đọc QR. Tên chủ tài khoản chính thức lấy
từ Name Inquiry; nguồn/số dư, ngân hàng hỗ trợ, danh bạ và catalog lấy từ dữ liệu
nghiệp vụ qua `BankingData`. Adapter fixture chỉ ở test. Nhà mạng/phí/tổng tiền
do quy tắc catalog tính.

`TransferDraftState.missingFields()` kiểm ngân hàng, STK, tiền, tên lookup
và nguồn. Nội dung trống được điền mặc định theo ngôn ngữ. `TopupDraftState.missingFields()`
kiểm nguồn, SĐT, nhà mạng và mệnh giá hợp lệ. Phí/tổng tiền là dữ liệu tính toán.
Sau kiểm ô thiếu, processor vẫn kiểm hạn mức/số dư trước PENDING_CONFIRM.
Nếu nhiều ứng viên khác nhau, giữ ô chưa xác định và yêu cầu nhập rõ hơn.

## FE và response

Hành vi hiển thị theo Figma và bảng mapping màn hình được cập nhật trong
[Mapping Chat → Mobile](mobile-rendering.md). Màn chuyển tiền mở phần tổng hợp;
form sửa chỉ mở khi khách thao tác, không nằm trong tin nhắn chat.

POST chỉ trả `chatId` và `messages` gồm tin USER/SAMI của lượt. Open thêm config;
history trả items/nextCursor/hasMore. Tin Sami luôn có `draft`: snapshot đầy đủ
hoặc null. Phiếu có taskType, draftId, version, status, missingFields và dữ liệu
hiển thị. Không cần tìm blocks hoặc ghép active_draft.

React append tin mới, prepend history và merge theo messageId. USER.messageId bằng
UUID chuẩn viết thường của request clientMessageId; response bỏ clientMessageId.
SAMI dùng ID server. [Chi tiết và migration](user-message-id.md). Tin Sami
có cặp `(createdAt,messageId)` mới nhất quyết định phiếu đang mở; đọc trang cũ
không phục hồi phiếu cũ. Cursor dùng cặp thời gian/ID.
Form nghiệp vụ gửi PATCH với draftId trên URL, version/changes trong body và
request ID ở header. Version cũ trả STALE_DRAFT. API tạo một SAMI, không tạo USER.
Ảnh gốc lưu qua adapter local tại `chat.storage.directory`, mặc định `.local/uploads`;
request AI vẫn dùng Base64 gốc. History/DB giữ metadata và attachment.url khi lưu
thành công. GET URL kiểm chủ phiên; TEXT không submit upload. [Cấu hình và retry ảnh](local-image-storage.md).

## Retry và DB

Giữ bốn bảng: chat_session (phiên/current_draft_id), chat_message (snapshot tin),
chat_turn (idempotency/trạng thái/replay), transfer_draft (draft hiện tại của cả hai
nghiệp vụ). JPA entity tách khỏi DTO AI/API; Liquibase quản lý schema.

Transaction đầu nhận lượt và ghi tin khách. Commit trước lời gọi AI/banking.
Transaction cuối kiểm attempt token, deadline và base draft/version, rồi lưu kết
quả. Unique chat/client ID + hash ngăn cùng ID khác payload. COMPLETE replay kết
quả cũ; PENDING còn hạn trả 409, retry cùng payload sau deadline được tiếp quản khi
base còn khớp. FAILED cần tin mới. Không distributed lock hoặc Redis.

`ChatMapper` là boundary typed: đọc CLOB trực tiếp thành model/response hiện hành,
không dò alias hoặc dựng lại snapshot cũ. Changelog đã áp dụng không sửa.
Cột image_failures cũ không còn mapped hoặc dùng trong runtime, giữ vật lý để
không yêu cầu migration phá dữ liệu.

## Package

| Package | Trách nhiệm |
| --- | --- |
| api/delegate, model/api | Delegate và request/response do OpenAPI sinh |
| api/request, api/advice, common/filter | Đọc request, hash và context customerId/ngôn ngữ |
| service, orchestrator | Nhận lượt, replay và điều phối nghiệp vụ; các kiểu Intent nằm cùng orchestrator |
| client/ai | HTTP AI, request/response/component và mapper typed |
| feature/transfer, feature/topup | Form, draft, quy tắc và processor từng nghiệp vụ |
| model | Contract nội bộ dùng chung cho draft |
| entity, repository, mapper | JPA, hai transaction, lịch sử/replay và snapshot |
| client/banking, client/transaction | Port tích hợp nghiệp vụ bên ngoài |
| common, config, utils | Auth, lỗi, ngôn ngữ, cấu hình và tiện ích chung |
| src/test | Fixture, adapter banking-mock và launcher local |

JSON tree chỉ ở boundary kiểm kiểu request/AI và canonical hash. Không có
bước chuyển DTO → Map → DTO trong nghiệp vụ. Không thêm engine form động hay
strategy factory. Thêm nghiệp vụ sau này bằng DTO ứng viên, form, processor và
đăng ký intent. Lựa chọn người thụ hưởng/mệnh giá giữ theo contract hiện có;
không thêm bộ suy luận sửa sai. Không có QR decoder/fallback, kho ảnh tạm,
blocks/phase/active_draft hoặc bộ đếm ảnh lỗi.

## Cấu hình

| Class trong config | Trách nhiệm |
| --- | --- |
| ChatConfiguration | Property chung: bật Chat/ảnh, giới hạn ảnh, thời hạn lượt |
| AiProperties | Property Azure: URL, key, timeout và provider |
| ClientConfiguration | Khởi tạo AI HTTP client |
| ChatLocaleConfiguration | Locale từ request context, mặc định tiếng Việt |
| JwtTokenConfiguration | Decoder JWT và kiểm issuer, hạn token, audience |
| OpenApiConfiguration | Metadata Swagger và xử lý schema nullable OpenAPI 3.1 |

POST result nhận status SUCCEEDED/FAILED do Mobile gửi và completedAt tùy chọn.
Chat không cần TransactionResultClient; quyền chủ phiên, snapshot thực thi và chống trùng vẫn được kiểm tra.

### JSON boundary — 07/12/2026

Chủ dự án xác nhận chưa go-live và chưa có dữ liệu cần hỗ trợ định dạng cũ.
`ChatMapper` chỉ nhận định dạng lưu trữ hiện hành:

- `chat_message.body_json` → `ChatMessage` sinh từ OpenAPI.
- `chat_turn.replay_json` → `SendResponse` sinh từ OpenAPI.
- `transfer_draft.task_type` → chọn `TransferDraftState` hoặc `TopupDraftState`
  để đọc `body_json`; không cần discriminator trong JSON.
- ID và thời gian công khai lấy từ entity khi đọc lịch sử.
- Danh sách mặc định và mệnh giá gợi ý được chuẩn hóa qua getter/setter của response.

Không còn `currentMessage`, `currentKeys`, alias snake/camel, blocks, active_draft,
truy tìm phiếu cũ hoặc dependency từ mapper xuống repository. JSON trong CLOB
vẫn cần serialize/deserialize, nhưng mapper không dùng JsonNode/ObjectNode.
Tên field JSON nội bộ của state hiện có được giữ, độc lập với camelCase Mobile.
AI giữ contract riêng; hash giữ JSON gốc để bảo toàn retry. Không thay migration,
không reset DB local và không sửa nội dung JSON khi đọc.

`Hashing.sha256` dùng chung cho lifecycle/canonical payload, không đổi chuỗi đầu
vào. Validation và điều phối vẫn thuộc service; converter AI riêng cho client.
