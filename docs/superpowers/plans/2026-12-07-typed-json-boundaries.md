# Kế hoạch thu hẹp JSON động trong Chat Service

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Chưa triển khai; chỉ là kế hoạch để chủ dự án duyệt.

**Goal:** Dùng DTO/record cho contract hiện hành, giới hạn JSON tree ở tương thích lịch sử và canonical hash.

**Architecture:** Tái sử dụng model OpenAPI và DTO AI hiện có. Không thêm một bộ DTO trùng lặp; tách đường đọc hiện hành và tương thích cũ chỉ khi có thể nhận dạng chắc chắn.

**Tech Stack:** Java 21, Spring Boot, Jackson 3, Lombok, JPA/Liquibase.

**Spec:** Yêu cầu trao đổi ngày 07/12/2026 và AGENTS.md; giữ contract Mobile/AI, retry và dữ liệu cũ.

## Global Constraints

- Không sửa code Java sinh từ OpenAPI, schema wire hoặc changeset đã áp dụng.
- Không đổi payload hash của lượt đã lưu; phân biệt omitted/null và kiểu JSON gốc.
- Không đổi lỗi HTTP/mã lỗi/ngôn ngữ hoặc chính sách strict input mà không duyệt riêng.
- Không chuyển toàn bộ sang GSON trong cùng đợt refactor.
- Giữ các thay đổi entity và log AI chưa commit, không ghi đè.

## Kết quả rà source

9 file main có JSON tree trực tiếp: StoredChatJson, Json, InboundMessageDeserializer, CanonicalPayload, StrictLifecycleBodyAdvice, ChatRepository, AiHttpClient, TopupCatalog và MinimalDraftSchemaMigration.

TopupCatalog.parse hiện chỉ thấy được gọi từ TestTopupCatalog trong test; không phải đường gọi banking runtime. Test dùng JSON tree để kiểm contract không bắt buộc chuyển.

## Review Focus

- AI bỏ qua field thuộc intent khác trước bind: không được mất hành vi này nếu bỏ tree.
- Missing/null/chuỗi số/số thực/field lạ: strict input và hash phải giữ hành vi cũ.
- Phiếu bằng nhau xét theo JSON được lưu, không mặc nhiên bằng equals trên Java.
- Replay snake_case/blocks/active_draft/ID USER cũ không được sai hoặc ghi lại DB khi đọc.
- Oracle migration và snapshot lịch sử không được thay đổi trong đợt này.

## Task 1: So sánh phiếu bằng dữ liệu typed

- [ ] Đọc toàn bộ field serialized và ignored của TransferDraftState/TopupDraftState/DraftProgress, đối chiếu sameDraft tại ChatRepository.
- [ ] Viết regression test cho phiếu không đổi, đổi dữ liệu, khác loại, null, version và trường không serialized.
- [ ] Thay valueToTree bằng so sánh typed tương đương. Ưu tiên equals trên model hiện có nếu tương đương hoàn toàn; nếu không, một helper so sánh rõ field, không tạo framework.
- [ ] Chạy JpaPersistenceTest, DraftLifecycleTest và test processor; commit riêng sau review.

## Task 2: Typed reader cho dữ liệu hiện hành

- [ ] Tái sử dụng ChatMessage/SendResponse từ OpenAPI và TransferDraftState/TopupDraftState; giữ facade StoredChatJson.
- [ ] Thiết kế nhận diện dữ liệu hiện hành trước khi bind, không catch mọi lỗi rồi fallback như dữ liệu cũ.
- [ ] Chọn loại phiếu bằng task_type của entity khi caller đã có; với JSON độc lập, đọc discriminator nhỏ hoặc header record rồi bind đúng loại. Kiểm lịch sử thiếu discriminator.
- [ ] Chỉ tách LegacyStoredChatReader khi việc tách làm source dễ đọc hơn; giữ tree ở phần alias, blocks, active_draft và truy tìm snapshot cũ.
- [ ] Pin test message/replay mới và cũ, timestamps/ID, history cursor, snapshot cũ, kết quả giao dịch. Không update dữ liệu khi đọc.
- [ ] Chạy StoredChatJsonTest, GeneratedResponseContractTest, JpaPersistenceTest, DraftLifecycleTest; commit riêng.

## Task 3: Rà custom deserializer AI

- [ ] Pin test field không thuộc intent, field bị bỏ qua có kiểu sai, intent unknown và field đúng có kiểu sai.
- [ ] Dùng UnderstandResponse và AiResponseCandidateFields hiện có; đánh giá typed envelope tại client nếu thật sự cần trước khi bind field theo intent.
- [ ] Chỉ bỏ custom tree deserializer khi giữ được hành vi lọc field trước bind. Không đơn giản deserialize toàn bộ rồi mapper mới lọc vì field ngoại intent sai kiểu có thể làm hỏng cả response.
- [ ] Nếu DTO mới tăng phức tạp, giữ tree rất nhỏ tại HTTP boundary, không đưa vào processor.
- [ ] Chạy AiClientTest, UnderstandResponseTest, mapper và contract test. Giữ correlation, lỗi HTTP/JSON và log DEBUG.

## Task 4: TopupCatalog chỉ phục vụ fixture

- [ ] Xác nhận lại tất cả caller trước xóa/chuyển.
- [ ] Đưa đọc fixture sang TestTopupCatalog; dùng record test cho dataKey/status/isDeleted/additionalData nếu cần.
- [ ] TopupCatalog main chỉ giữ amounts/defaultAmount/fee; giữ logic giá trị/phí/default tương đương trong fixture adapter, không thêm record runtime không có caller.
- [ ] Chạy TopupRulesTest và test topup/fixture liên quan.

## Task 5: Request boundary và hash — giữ tree tối thiểu

- [ ] Không thay CanonicalPayload bằng hash của DTO vì có thể đổi nghĩa retry, omitted/null và coercion.
- [ ] Rà typed bind MessageRequest/EditDraftRequest/UpdateDraftResultRequest với reader strict riêng, không thay global mapper tùy tiện.
- [ ] Pin unknown field, scalar coercion, thiếu/null, enum, image field lạ, integer overflow, cùng payload khác thứ tự key và replay cũ.
- [ ] Chỉ thay các đoạn kiểm tay bằng bind/Bean Validation khi mã lỗi và HTTP tương đương; nếu không giữ boundary hiện tại trong đợt đầu.
- [ ] Json.node vẫn cần cho legacy/hash/test; không đổi JsonNode thành JsonObject hoặc Map để coi là đã typed.

## Task 6: Kiểm tra và bàn giao

- [ ] Không sửa MinimalDraftSchemaMigration; JsonNode tại migration là chủ đích tương thích dữ liệu cũ.
- [ ] Rà import/caller còn dư, cập nhật mô tả boundary ở docs/typed-chat-flow.md; không cần đổi OpenAPI/Postman/DB nếu contract giữ nguyên.
- [ ] Java 21: mvn -B fmt:format verify; nếu IntelliJ mở dùng service.build.directory riêng.
- [ ] Chạy node --test scripts/project-layout.test.mjs. Đối chiếu số test baseline 301 và bổ sung regression thực sự cần.
- [ ] Review diff schema AI/Mobile, migration và hash trước commit. Không gọi production upstream chỉ để kiểm refactor.

## Thứ tự đề xuất

Làm Task 1, 2, 4 trước. Task 3 và 5 chỉ tiếp tục nếu chứng minh giảm code mà giữ hành vi. Không đặt mục tiêu xóa sạch JsonNode bằng mọi giá.


## K?t qu? th?c hi?n 07/12/2026

- Task 1: sameDraft d?ng equals tr?n model typed. Regression ??i chi?u typed equality v?i JSON equality cho b?n sao, version, tr?ng th?i, progress, ngu?n ti?n, fee, totalAmount v? options; kh?ng th?m comparator/framework.
- Task 2: ??c domain draft b?ng DraftHeader record r?i bind v?o state ??ng lo?i. Message canonical bind v?o ChatMessage c?a OpenAPI; gi? ki?m nh?n d?ng shape tr??c bind, kh?ng catch l?i r?i fallback. Message/replay c? v?n d?ng StoredChatJson. Kh?ng t?ch th?m LegacyStoredChatReader v? ch?a gi?m ?? ph?c t?p. Kh?ng ghi l?i DB.
- Task 3: gi? custom deserializer AI: ph?i l?c field ngo?i intent tr??c typed bind; m?t envelope DTO m?i s? th?m l?p v? v?n c?n x? l? field ??ng. Kh?ng thay b?ng bind to?n b? r?i l?c.
- Task 4: chuy?n parser TopupCatalog sang TestTopupCatalog; model fixture d?ng record Settings/Setting/Additional. C?c caller parse v? method-reference trong test banking c?ng ?? ???c chuy?n (r? ban ??u ch?a li?t k? h?t method-reference).
- Task 5: gi? request boundary/canonical hash v? migration. Kh?ng ??i payload hash, coercion, m? l?i ho?c GSON.
- Kh?ng ??i OpenAPI, DB, contract AI/Mobile; kh?ng commit ph?n n?y t? ??ng. C?c thay ??i entity v? log AI tr??c ?? v?n ???c gi?.

X?c minh: `mvn -B fmt:format verify` BUILD SUCCESS, 304 test, 0 failures/errors/skipped; layout 5/5. Log `.local/typed-json-final.log`. Diff OpenAPI/contracts/migration kh?ng ??i; diff --check ??t.

Review ti?p theo: b? fast path ChatMessage v? b? qua publicDraft normalization (defaultAmount/options/missingFields). Gi? chu?n h?a chung tr??c model OpenAPI; regression camelCase topup c? defaultAmount ngo?i options ???c b? sung. Hashing SHA-256 ???c gom v?o utils, kh?ng ??i preimage.
