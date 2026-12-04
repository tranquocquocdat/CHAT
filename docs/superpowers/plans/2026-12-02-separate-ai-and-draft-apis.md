# Tách API AI và nghiệp vụ — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** POST messages chỉ xử lý TEXT/IMAGE qua AI; form/lựa chọn typed dùng PATCH,
kết quả giao dịch dùng POST result, dùng chung cho chuyển tiền và nạp điện thoại.

**Architecture:** Giữ ChatService cho message, tách DraftEditService và
TransactionResultService không phụ thuộc AiClient. Chia sẻ kiểm chứng/form/banking
giữa các processor, không biến PATCH thành MessageRequest ACTION. Cả ba luồng
vẫn lưu snapshot/tin trong DB để GET lịch sử thống nhất.

**Tech Stack:** Java 21, Spring Boot theo POM hiện tại, generated OpenAPI
controller/model, JPA, Liquibase, DTO/record, React/TypeScript.

**Spec:** [Draft lifecycle](../../draft-lifecycle-design.md),
[OpenAPI đề xuất](../../../contracts/draft-lifecycle.openapi.yaml).

## Global Constraints

- Làm trên main, không tự tạo branch/worktree; không gộp hoặc xóa thay đổi sẵn có của người dùng.
- Hai API mới dùng chung cả transfer.domestic và mobile.topup; tổng cộng sáu API Mobile–Chat cốt lõi.
- POST messages hợp lệ mới: TEXT/IMAGE gọi AI một lần; replay/validation error không gọi AI.
- PATCH sửa form/chọn Bene/mệnh giá và POST result: không gọi AiClient hoặc ChatService.send.
- JSON camelCase; số tiền nguyên VND; STK/SĐT chuỗi; UUID canonical lowercase.
- POST messages dùng clientMessageId, tạo USER/SAMI; PATCH/result dùng requestId, chỉ tạo SAMI.
- Nút chọn dữ liệu typed không tạo/gửi TEXT hoặc USER giả; nhắn tay vẫn qua AI.
- Giữ bốn bảng, thêm migration mới; không sửa changeset đã áp dụng hoặc xóa JSON cũ.
- Không transaction xuyên HTTP; khóa/fencing/idempotency bằng DB, không Redis/distributed lock.
- Không tin status thành công Mobile tự khai; kết quả cần upstream xác minh.
- Chưa có contract tra cứu kết quả thật: adapter runtime phải từ chối ghi thành công, không dùng fixture giả làm kết quả thật.
- Kiểm thử bằng DB/cổng riêng; không dừng IntelliJ. Không commit toàn bộ dirty tree.

## Review Focus

- Option bị sửa trên client: server vẫn kiểm ngân hàng/STK, lookup tên hoặc catalog mệnh giá; không dùng tên/phí client tự đặt.
- Reply/retry nhầm route: giữ đúng operation, UUID, URL và payload; không chuyển PATCH thành message hoặc tạo USER giả.
- Kết quả đến sau khi sửa/đóng/tạo phiếu mới: gắn đúng executedVersion; không ghi đè phiếu mới hoặc mở lại phiên.
- Mất kết quả tài chính: retry đồng bộ Chat, không chạy lại lệnh trừ tiền vì Chat timeout.
- Lịch sử ACTION cũ và client chưa chuyển: snapshot cũ vẫn đọc; sau cutover ACTION bị từ chối, không âm thầm đi qua nhánh non-AI của message.

## Bảng API mục tiêu

| API | Gọi AI | Response / mục đích |
|---|---|---|
| POST /sami/v1/chats | Không | Mở phiên, lời chào theo header |
| POST /sami/v1/chats/{chatId}/messages | Một lần cho TEXT/IMAGE mới hợp lệ | USER/SAMI của lượt |
| GET /sami/v1/chats/{chatId}/messages | Không | items/nextCursor/hasMore từ DB |
| DELETE /sami/v1/chats/{chatId} | Không | Kết thúc phiên |
| PATCH /sami/v1/chats/{chatId}/drafts/{draftId} | Không | Sửa form hoặc áp dụng lựa chọn typed; một SAMI |
| POST /sami/v1/chats/{chatId}/drafts/{draftId}/result | Không | Kết quả đã xác minh; một SAMI |

Tên placeholder `{chat}` của OpenAPI đang chạy và `{chatId}` trong mô tả cùng
chỉ segment UUID phiên; giữ tên binding generated hiện có khi tích hợp, không
tạo một route HTTP khác vì đổi tên placeholder. Catalog hỗ trợ local không tính
trong sáu API tích hợp này.

### Task 1: Tách processor AI và chỉnh sửa typed

**Files:**
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/feature/transfer/service/TransferProcessor.java`
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/feature/topup/service/MobileTopupProcessor.java`
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/service/ConversationOrchestrator.java`
- Reuse/refactor: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/service/validation/DraftActions.java`
- Test: các `TransferProcessorTest`, `MobileTopupProcessorTest` và test application mới.

**Interfaces:** mỗi processor cung cấp `edit(String owner, DraftType previous,
DraftChanges changes): ProcessedTurn` bên cạnh xử lý AI. Hàm hoàn tất chung kiểm
banking, form, số dư/hạn mức và dựng text; edit không nhận MessageRequest/AiResponse.

- [ ] Viết test sửa form/chọn Bene/mệnh giá trực tiếp bằng DTO, gồm giá trị client bị thay đổi và field sai loại phiếu.
- [ ] Chạy test mới, xác nhận thất bại trước khi thêm interface.
- [ ] Tách apply AI fields và apply typed changes; chia sẻ resolve/validate form, tránh lặp logic tài chính.
- [ ] Giữ nhánh ACTION cũ chỉ tạm thời trong runtime để Task 5 chuyển client; PATCH ở Task 3 phải gọi interface typed trực tiếp.
- [ ] Chạy test processor và kiểm không có phụ thuộc AiClient trong luồng edit.

### Task 2: Persistence hỗ trợ thao tác không có USER và kết quả cuối

**Files:**
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/entity/ChatTurnEntity.java`
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/repository/ChatTurnJpaRepository.java`
- Modify/refactor: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/repository/ChatRepository.java`
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/mapper/StoredChatJson.java`
- Add new changeset through `sacompay-chat-service/src/main/resources/db/changelog/db.changelog-master.xml`.
- Test: `JpaPersistenceTest`, `LiquibaseMigrationTest`, `StoredChatJsonTest`.

**Interfaces:** reserve/finish edit nhận metadata typed và tạo một SAMI; commit
result nhận VerifiedTransactionResult đã xác minh. Không yêu cầu user_message_id
cho hai operation mới; operation MESSAGE giữ ràng buộc cũ.

- [ ] Viết test rollback/replay không USER, cùng requestId khác operation, unique kết quả và nâng DB cũ không mất dữ liệu.
- [ ] Thêm operation default MESSAGE, nullable user_message_id có kiểm tra theo operation và transaction_key unique cho kết quả cuối.
- [ ] Hash chứa operation/URL/body, loại metadata HTTP; giữ namespace UUID theo phiên.
- [ ] Tách phần lock/commit chung khỏi giả định SendResponse luôn có hai tin.
- [ ] Kiểm worker muộn không ghi đè trạng thái cuối; cập nhật current_draft_id chỉ khi trỏ đúng phiếu kết thúc.
- [ ] Chạy persistence/migration tests trên DB riêng và đọc lại snapshot cũ; không migrate DB IntelliJ trong bước test.

### Task 3: API PATCH sửa form và áp dụng lựa chọn

**Files:**
- Modify: `sacompay-chat-service/src/main/resources/static/api.yaml` (bổ sung PATCH, chưa bỏ ACTION ở bước này).
- Generate: controller/delegate/model qua Maven vào target, không sửa file generated bằng tay.
- Create: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/service/DraftEditService.java`
- Create: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/api/delegate/DraftLifecycleApiDelegateImpl.java`
- Create typed request/response mapping in `api/dto` and `api/mapper` theo spec.
- Test: `sacompay-chat-service/src/test/java/vn/sacompay/chat/draft/DraftEditApiTest.java`.

**Interface:** `DraftEditService.edit(chatId, draftId, owner, EditDraftRequest)`
trả DraftLifecycleResponse một tin SAMI. Không gọi lại API message hoặc AiClient.

- [ ] Viết test cả hai loại phiếu, sửa không đổi, không đạt nghiệp vụ, sai chủ, stale version, cùng ID khác payload, retry và cạnh tranh.
- [ ] Viết assertion số AI call bằng 0 cho sửa form và bấm option typed; kiểm không sinh USER giả.
- [ ] Thêm operation editDraft vào OpenAPI và implement delegate/service dùng Task 1–2.
- [ ] Chặn sửa phiếu không hiện tại/kết thúc; giữ version nếu no-op, tăng khi thay đổi.
- [ ] Chạy API/schema tests; ghi lại ví dụ response thực tế, gồm PENDING_INPUT chặn xác nhận.

### Task 4: API result và adapter xác minh upstream

**Files:**
- Modify: `sacompay-chat-service/src/main/resources/static/api.yaml` (bổ sung result và TransactionReceipt).
- Create: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/service/TransactionResultService.java`
- Create: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/client/transaction/TransactionResultClient.java`
- Create: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/model/transaction/VerifiedTransactionResult.java`
- Modify: delegate lifecycle, ChatMessage DTO/mapper, history mapping, draft status/model.
- Test: `sacompay-chat-service/src/test/java/vn/sacompay/chat/transaction/TransactionResultApiTest.java`.

**Interfaces:** result client tra transactionId theo taskType và trả kết quả có
owner, draftId/executedVersion, trạng thái cuối, số tiền/đích/nguồn và thời gian
chính thức. URL/header/status mapping chỉ cấu hình sau khi có contract upstream.

- [ ] Dùng stub trong test để kiểm success/failure, pending, timeout, sai chủ/snapshot/dữ liệu, duplicate ID và transactionId.
- [ ] Kiểm response một SAMI, transaction thuộc version đã thực hiện; draft là active snapshot hoặc null, không nhất thiết cùng draftId.
- [ ] Thực hiện lookup ngoài transaction; commit result/tin/replay atomic qua Task 2. Chưa cuối/lookup lỗi không ghi replay hoàn tất.
- [ ] Kiểm callback muộn khi có phiếu mới hoặc phiên đóng, cùng callback hai lần song song, worker sửa phiếu chạy muộn.
- [ ] Khi adapter thật chưa cấu hình, trả RESULT_LOOKUP_UNAVAILABLE; không ghi SUCCEEDED từ request Mobile.
- [ ] Chạy API/persistence/history tests. Không nối thực thi tài chính hoặc tạo endpoint upstream giả.

### Task 5: Chuyển React, Mobile contract và Postman sang route đúng

**Files:**
- Modify: `frontend/src/types.ts`, `frontend/src/local-api.ts`, `frontend/src/chat-state.ts`
- Modify: `frontend/src/DraftChoices.tsx`, `frontend/src/ChatPanel.tsx`, `frontend/src/BusinessConfirmation.tsx`
- Modify: `frontend/src/response-model.ts`, message/history/result rendering.
- Modify: `scripts/generate-postman.mjs`, generated collections và tài liệu liên quan.
- Test: FE state/options/edit/result integration và Chrome smoke tests phù hợp.

**Interfaces:** `sendMessage`, `editDraft`, `syncTransactionResult` là các hàm riêng.
PendingOperation là union typed theo ba operation; retry không đổi route/body/ID.

- [ ] Viết test bấm Bene/mệnh giá gửi PATCH với bankCode/accountNo hoặc amount, không POST messages, không điền composer để gửi TEXT.
- [ ] Chỉ message tạo USER optimistic; edit/result merge một SAMI server. Form lỗi giữ dữ liệu khách đang sửa và thông báo BE.
- [ ] Tách cập nhật UI sau message/edit khỏi result; result không tự điều hướng theo draft của phiếu khác.
- [ ] Thêm luồng sửa topup trên màn xác nhận bằng typed form, không đưa form vào khung chat.
- [ ] Nếu chưa có thực thi thật, giữ màn kiểm tra hiện tại và không giả lập đã chuyển/nạp; callback handler chỉ nối khi có transactionId thật.
- [ ] Postman tách folder messages AI, PATCH form/options và result; test call count/định dạng một hay hai tin theo từng API.
- [ ] Kiểm 375px/desktop, replay/history, đóng/mở phiên, callback timeout; `npm test` và `npm run build` đạt.

### Task 6: Bỏ ACTION khỏi messages và chuẩn hóa bàn giao

**Files:**
- Modify: OpenAPI MessageRequest/MessageType, generated model/delegate, `api/dto/MessageRequest.java`, `InboundMessageDeserializer.java`, MessageValidator.
- Modify: ChatService/ConversationOrchestrator/ChatRepository và FE SendInput/SendPayload chỉ còn TEXT/IMAGE.
- Remove khi không còn caller runtime: ActionInput/ActionType và các nhánh dispatch ACTION; validator form typed vẫn giữ.
- Keep: StoredChatJson read compatibility cho snapshot/replay JSON cũ.
- Modify: Postman, docs/team-contract.md, docs/mobile-rendering.md, docs/mobile-topup.md và Confluence.

- [ ] Viết test ACTION hoặc có field action tại POST messages trả 400, AI call=0; TEXT/IMAGE mới hợp lệ call=1; replay call=0.
- [ ] Kiểm không còn UI/Postman gửi ACTION hoặc chuyển option thành TEXT. Câu khách tự nhập có số tiền/SĐT vẫn là TEXT hợp lệ qua AI.
- [ ] Bỏ nhánh ACTION trong message sau khi client đã chuyển route. Nếu rollout không đồng thời, triển khai PATCH trước và chốt phiên bản client chuyển đổi trước bước này.
- [ ] Giữ GET lịch sử cũ; không hứa retry request ACTION cũ qua endpoint đã thay contract. Khách/client phải lấy trạng thái mới, không đổi ID của lượt cũ rồi chạy lại vô điều kiện.
- [ ] Xuất snapshot OpenAPI từ YAML, build generated sources; chạy tests BE/FE và kiểm schema Postman.
- [ ] Rà diff theo task, giữ nguyên thay đổi khác của người dùng; chỉ commit phần được chốt khi có yêu cầu thực thi/commit.

## Điều kiện hoàn tất

Lệnh kiểm tra theo task (từ repo root; task mới phải có test trước khi triển khai):

| Task | Lệnh | Kết quả cần có |
|---|---|---|
| 1 | `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 '-Dtest=TransferProcessorTest,MobileTopupProcessorTest' test` | Sửa typed và xử lý AI cho cả hai intent đều đạt |
| 2 | `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 '-Dtest=JpaPersistenceTest,LiquibaseMigrationTest,StoredChatJsonTest' test` | Migration/replay/rollback và dữ liệu cũ đạt |
| 3 | `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 '-Dtest=DraftEditApiTest' test` | PATCH hai intent không AI, một SAMI, có stale/replay/concurrency |
| 4 | `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 '-Dtest=TransactionResultApiTest' test` | Xác minh, kết quả muộn, idempotency và sai chủ đạt |
| 5 | `npm.cmd --prefix frontend test` rồi `npm.cmd --prefix frontend run build` | Các pending operation đúng route; chọn option không tạo TEXT/USER giả |
| 6 | `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 test` và test Postman sau cập nhật | ACTION bị từ chối, TEXT/IMAGE mới gọi AI một lần, replay không gọi lại |

- Chỉ có POST messages mới hợp lệ đi qua AI; mọi nghiệp vụ typed không gọi AI.
- Hai API mới chạy được hoặc result trả lỗi cấu hình rõ ràng khi thiếu upstream, không trả thành công giả.
- Sửa/lựa chọn typed có version/retry; kết quả ghi đúng một lần và không thay phiếu mới.
- Tổng cộng sáu API cốt lõi; không thêm API edit riêng cho từng intent.
- Runtime spec, generated source, FE, Postman và Confluence khớp cùng phiên bản.
- Không có migration/code được thực thi chỉ vì viết xong planning này.
