# Conversation Decision Handlers Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Làm rõ tổ hợp intent/relation/change_type ứng với quyết định nào và handler nào, giữ contract Mobile/AI.

**Architecture:** ConversationOrchestrator gọi AI một lần, giữ guard chung và tìm IntentHandler. ConversationDecisionResolver chỉ quyết định CREATE_DRAFT/UPDATE_DRAFT/CANCEL_DRAFT/KEEP_DRAFT cho intent có phiếu. Hai business handler hiện có xử lý tạo/cập nhật; DraftLifecycleHandler xử lý giữ/hủy. Repository vẫn là nơi duy nhất ghi DB.

**Tech Stack:** Java 21, Spring Boot hiện có, Lombok, JPA/Liquibase; không thêm dependency.

**Spec:** Yêu cầu chủ dự án trong cuộc trao đổi ngày 04/12/2026; contract đối chiếu ở `docs/azure-contract-review.md`, nguồn AI page 2524020838 version 9. Chủ dự án đã yêu cầu thực thi trong cuộc trao đổi. Hoàn thành với 234 tests BE và 27 script/mock tests đạt; xem docs/verification.md.

## Global Constraints

- Làm trên main; không tự tạo nhánh/worktree, commit hoặc restart.
- Giữ wire DTO, tên/value JSON AI/Mobile, header, schema DB và applied migrations.
- TEXT/IMAGE gọi AI một lần; PATCH sửa phiếu và POST đồng bộ kết quả không qua AI.
- Giữ transaction ngắn, fencing, version, hash/replay và cursor hiện có.
- Không bật thêm FAQ/account inquiry/handoff, không thêm memory, workflow framework, QR fallback, evidence engine hoặc danh mục TB mới.
- Giữ guard ảnh/an toàn hiện tại trong bước này. Những khác biệt NOT_A_DOCUMENT và safety.location đã ghi ở tài liệu review, cần xử lý thành thay đổi hành vi riêng.
- NEW_RECIPIENT được đề xuất tạo phiếu mới khi relation là NEW hoặc CONTINUE; đây là thay đổi hành vi có chủ ý so với việc chỉ dựa vào relation trong code hiện tại.

## Thiết kế và thứ tự quyết định

Không suy hành vi từ change_type một mình: cần intent đã đăng ký, loại phiếu hiện tại, relation và change_type. Bảng xét từ trên xuống, kết quả đầu tiên thắng.

Guard AI lỗi/an toàn/ảnh vẫn chạy trước bảng và giữ phiếu. Intent không đăng ký giữ phiếu và trả phản hồi unknown hiện có. Intent đã đăng ký nhưng không có draftType được gọi trực tiếp như hiện tại, giữ khả năng mở rộng Q&A mà không bật Q&A mới.

| Điều kiện đối với intent có phiếu | Action | Handler |
| --- | --- | --- |
| CANCEL, có phiếu cùng nghiệp vụ | CANCEL_DRAFT | DraftLifecycleHandler |
| CANCEL, không có phiếu hoặc phiếu thuộc nghiệp vụ khác | KEEP_DRAFT | DraftLifecycleHandler; phản hồi phù hợp, không đóng nhầm |
| NONE, bất kỳ relation | KEEP_DRAFT | DraftLifecycleHandler |
| OTHER, intent cùng nghiệp vụ hoặc không có phiếu | KEEP_DRAFT | DraftLifecycleHandler |
| Intent khác nghiệp vụ đang mở, change là FILL/CORRECTION/NEW_RECIPIENT | CREATE_DRAFT | Business handler theo intent, đóng phiếu cũ |
| NEW_RECIPIENT, relation NEW/CONTINUE | CREATE_DRAFT | Business handler theo intent, không mang người nhận/tiền/nội dung cũ sang |
| Không có phiếu, relation NEW/CONTINUE, change FILL/CORRECTION | CREATE_DRAFT | Business handler theo intent |
| Có phiếu cùng nghiệp vụ, NEW + FILL | CREATE_DRAFT | Business handler theo intent, đóng phiếu cũ |
| Có phiếu cùng nghiệp vụ, NEW + CORRECTION | UPDATE_DRAFT | Business handler theo intent, giữ hành vi hiện tại |
| Có phiếu cùng nghiệp vụ, CONTINUE + FILL/CORRECTION | UPDATE_DRAFT | Business handler theo intent |

CREATE_DRAFT với phiếu trước đó: business handler nhận previous=null để dựng phiếu mới và dùng các dữ liệu của lượt hiện tại. Nguồn tiền mặc định vẫn theo banking như hiện tại. Chỉ yêu cầu đóng phiếu cũ khi kết quả thực sự có draft ID mới, không đóng sớm trước HTTP/banking hoặc trước khi ghi kết quả.

UPDATE_DRAFT giữ ID, gộp dữ liệu rồi để processor tính missingFields, lookup, policy và status. CANCEL_DRAFT trả ProcessedTurn(null, text, true); repository đóng phiếu và xóa current_draft_id. KEEP_DRAFT trả snapshot cũ/text, không sửa phiếu hoặc version nghiệp vụ. Tin nhắn và replay vẫn được lưu theo flow hiện tại.

## File structure và interface

Các đường dẫn Java dưới đây tính từ `sacompay-chat-service/src/main/java/io/marketplace/services/chat/`.

| File | Trách nhiệm |
| --- | --- |
| `orchestrator/ConversationAction.java` (mới) | Enum CREATE_DRAFT, UPDATE_DRAFT, CANCEL_DRAFT, KEEP_DRAFT |
| `orchestrator/ConversationDecision.java` (mới) | Record (ConversationAction action, String replyKey); replyKey chỉ cho KEEP/CANCEL |
| `orchestrator/ConversationDecisionResolver.java` (mới) | `resolve(TaskType target, IntentContext context)` trả ConversationDecision; pure decision, không AI/DB/banking |
| `orchestrator/handler/DraftLifecycleHandler.java` (mới) | `handle(IntentContext context)` trả ProcessedTurn cho KEEP/CANCEL; không implement IntentHandler để tránh đưa intent giả vào intents_enabled |
| `orchestrator/ConversationOrchestrator.java` | Một lần AI, guard, lookup handler, resolve, dispatch và đóng phiếu bị thay thế |
| `intent/IntentContext.java` | Thêm ConversationDecision cho call hiện tại, giữ builder; không phải wire DTO |
| `feature/transfer/handler/DomesticTransferHandler.java` | CREATE truyền previous=null; UPDATE truyền draft hiện tại |
| `feature/topup/handler/MobileTopupHandler.java` | Cùng nguyên tắc cho topup |
| Hai processor hiện có | Bỏ tự quyết định fresh bằng relation/change_type; previous=null nghĩa là tạo mới, khác null nghĩa là cập nhật |

Không thêm ActionHandlerRegistry hoặc interface generic mới. IntentHandlerRegistry hiện tại tiếp tục quản lý business handler, không bị nhân đôi.

## Review Focus

- OTHER cùng nghiệp vụ không được biến thành cập nhật bởi correction/new_recipient.
- NONE với intent khác không được đóng phiếu hiện tại.
- Hủy sai nghiệp vụ/không có phiếu không được đóng nhầm hoặc tạo phiếu.
- Chỉ đóng phiếu cũ khi tạo được phiếu mới; lỗi AI/banking giữ nguyên dữ liệu cũ.
- Retry trả đúng response cũ, không chạy lại handler/cập nhật phiên bản.

## Task 1: Bộ quyết định và bảng test

**Files:** Create ConversationAction, ConversationDecision, ConversationDecisionResolver như trên; test mới `src/test/java/io/marketplace/services/chat/orchestrator/ConversationDecisionResolverTest.java`.

- [x] Viết parameterized tests phủ mọi tổ hợp 3 relation × 5 change_type × không có/cùng/khác loại phiếu. Assert action/replyKey theo bảng ưu tiên, nhất là năm điểm Review Focus tương ứng.
- [x] Chạy test trước, xác nhận thiếu resolver; triển khai pure resolver bằng if/switch và enum hiện có. Không cấu hình rule động.
- [x] Chạy test đạt và review bảng quyết định; không dùng các câu người dùng hoặc keyword để suy intent.

## Task 2: Dispatch qua handler và bỏ quyết định trùng ở processor

**Files:** Modify IntentContext, ConversationOrchestrator, hai business handler và processor; create DraftLifecycleHandler. Tests: ConversationOrchestratorTest, TransferProcessorTest, MobileTopupProcessorTest.

- [x] Thêm test NEW_RECIPIENT + CONTINUE tạo draft ID mới, không mang tiền/nội dung cũ. Test KEEP/CANCEL không gọi processor và một lời gọi AI mỗi lượt. Test registered non-draft intent không bị chặn bởi NONE/OTHER.
- [x] Implement theo interface trên; pure resolver quyết một lần. Giữ thứ tự guard và chính sách ảnh/an toàn hiện tại. Đóng phiếu bị thay thế sau khi nhận kết quả handler.
- [x] Processor chỉ nhận previous hoặc null, bỏ logic relation/change_type trùng. Cập nhật unit tests gọi trực tiếp processor để truyền previous/null theo hành vi mới tại boundary nội bộ; không sửa kỳ vọng wire/API.
- [x] Chạy các test trên, AI client/schema tests và mapper tests.

## Task 3: Persistence, regression và tài liệu

**Files:** Tests JpaPersistenceTest, DraftLifecycleTest và test HTTP phù hợp; docs/typed-chat-flow.md, docs/verification.md. Không đổi repository production nếu không có lỗi được chứng minh.

- [x] Test tạo chuyển tiền A → hủy A → tạo topup B; kiểm A CLOSED, session trỏ B, lịch sử giữ snapshot A, B không mang số tiền cũ.
- [x] Test đổi trực tiếp A → B và replay nguyên payload: không thêm draft/message hoặc tăng version lần nữa. Test lỗi giữ nguyên A.
- [x] Cấu hình mock TransactionResultClient trong các test context cần dùng: runtime đã bỏ bean fallback theo yêu cầu, không thêm lại fallback production để làm test xanh.
- [x] Chạy fmt và Maven verify với output/DB riêng; test FE/script phù hợp nếu có thay đổi ngoài BE (dự kiến không có). Kiểm diff contract/AI DTO/FE/migration không đổi.
- [x] Cập nhật sơ đồ/bảng quyết định và ghi kiểm thử thực tế; báo riêng thay đổi NEW_RECIPIENT và hành vi hủy không có phiếu. Không claim đã sửa các khác biệt ảnh/an toàn chưa triển khai.

## Phạm vi đã thực thi

- Dùng hai business handler hiện có cộng một DraftLifecycleHandler; không tạo handler cho mỗi tổ hợp enum.
- Đồng ý NEW_RECIPIENT với CONTINUE tạo phiếu mới; đây là phần sửa hành vi, không chỉ đổi cấu trúc.
- Guard ảnh/an toàn và Q&A/objection/AI references giữ phạm vi hiện tại; chưa mở rộng trong lần điều phối này.
