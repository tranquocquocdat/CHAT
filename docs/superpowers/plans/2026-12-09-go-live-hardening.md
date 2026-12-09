# Chat Service Go-live Hardening Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Hoàn thiện các điểm tích hợp và truy cập DB cần thiết trước khi đưa Chat vào SacomPay, giữ nguyên contract Mobile/AI.

**Architecture:** Giữ cấu trúc feature/client/repository và hai transaction hiện tại. Ưu tiên context production, cấu hình đúng artifact, hai index FK, đường đọc result đơn giản và giới hạn body; không mở một đợt chia lại toàn bộ source.

**Tech Stack:** Java 21, Spring Boot 4.1.1, OpenAPI generator 7.26.0, JPA/Liquibase, Oracle; H2 và React cho kiểm thử.

**Spec:** [Review và quyết định](../../reviews/2026-12-09-go-live-review.md).

## Global Constraints

- Làm trên main; giữ thay đổi chưa commit hiện có. Kế hoạch này chưa được thực thi.
- Không đổi endpoint, JSON/enum/role, hash/replay hoặc wire DTO AI/Mobile để làm gọn source.
- Không giữ transaction qua HTTP; không bỏ ownership, unique, session lock hoặc fencing.
- Không sửa SQL/Java/XML changeset đã áp dụng; thêm changeset mới. Giữ bốn bảng.
- Production dùng context/adapter của SacomPay common, không thêm JWT độc lập hoặc mock thành công vào main.
- Không thêm lại validation response upstream; chỉ giữ correlation, lỗi HTTP/JSON và quy tắc nghiệp vụ hiện có.
- Local giữ đường chạy H2/fixture riêng. Không dừng IntelliJ, reset DB hoặc chạy test vào schema người dùng.
- Không bật cache/storage production khi chưa đạt gate tương ứng; không chuyển Ollama trở lại main.

## Review Focus

- Common chưa gắn context hoặc chạy sai thứ tự filter: phải từ chối, không gán mọi request vào customer giả — Task 1.
- JAR chính chạy khác test classpath: phải chọn đúng profile, baseline và adapter, không lẫn H2/fixture — Task 2.
- FK thiếu index hoặc history keyset không seek hiệu quả trên Oracle: kiểm inventory và runtime plan thật — Task 3 và 7.
- Callback của version cũ sau khi sửa/chuyển nghiệp vụ: vẫn xác minh snapshot cũ, giữ nguyên phiếu mới — Task 4.
- JSON quá lớn không có Content-Length; upstream/upload chậm hơn deadline: chặn sớm và giữ fencing/retry — Task 5 và 6.

## Task 1: Context từ common, từ chối khi thiếu danh tính

**Files:**
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/utils/ContextUtils.java`
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/common/filter/RequestContextFilter.java`
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/common/constant/ChatProtocol.java`
- Test: `sacompay-chat-service/src/test/java/io/marketplace/services/chat/common/security/CustomerSessionIsolationTest.java`
- Test: `sacompay-chat-service/src/test/java/io/marketplace/services/chat/controller/RequestContextFilterTest.java`, `sacompay-chat-service/src/test/java/io/marketplace/services/chat/utils/ContextUtilsTest.java`
- Test/fixture: `sacompay-chat-service/src/test/java/io/marketplace/services/chat/common/security/FixtureContextFilter.java`.

**Interfaces:** Giữ `ContextUtils.customerId()`, `userName()`, `language()` và `RequestContext.ATTRIBUTE`. Common xác thực trước và cấp customerId/userName; Chat không nhận danh tính từ JSON/header client.

- [ ] Trong RequestContextFilterTest, gọi main filter trực tiếp, không đi qua fixture filter: request không có trusted context bị 401 và không gọi chain. Kiểm tương tự khi customerId null/blank hoặc client giả mạo X-CustomerId. Context hợp lệ lưu đúng customer/userName; customer khác không đọc/sửa/result/ảnh của phiên.
- [ ] Chạy test để thấy thiếu-context còn được nhận do mock fallback.
- [ ] Bỏ fallback customer production; dùng UnauthorizedException với mã AUTHENTICATION_REQUIRED hiện có. Cho filter bắt BusinessException để lỗi danh tính cũng được trả envelope/401 đúng, không chỉ bắt ApiException như hiện tại. Chuyển mặc định giả sang test filter để local vẫn chạy; giữ ngôn ngữ và việc dọn ThreadLocal, kể cả khi thiếu danh tính.
- [ ] Kiểm filter order với common trong assembly SacomPay; nếu common chưa có trong workspace, ghi gate chưa đạt, không dựng một JWT thay thế.
- [ ] Chạy test isolation/context/header hiện hữu; commit riêng thay đổi đã kiểm chứng khi được yêu cầu thực thi/commit.

## Task 2: Chốt đường chạy production và sửa hai test cấu hình lệch

**Files:**
- Modify: `scripts/runtime-config.test.mjs`
- Modify as needed: `sacompay-chat-service/src/test/java/io/marketplace/services/chat/config/RuntimeProfileConfigurationTest.java`
- Modify: `docs/service-build.md`, `docs/oracle-migration-handoff.md`
- Review: `sacompay-chat-service/src/main/resources/application.yml`, `application-sacompay.yml`, `sacompay-chat-service/Dockerfile`
- Review integration ports: `client/banking/{BankInfoClient,BeneClient,BankingData}.java`, `client/transaction/TransactionResultClient.java`.

**Interfaces:** Default local dùng launcher test hiện có. Bản triển khai chọn tường minh `SPRING_PROFILES_ACTIVE=sacompay`, Oracle secret và baseline root; các port được lib nội bộ cung cấp bean.

- [ ] Sửa test Node về đúng hai quyết định: Redis dependency chỉ phục vụ cache, không có lease/distributed lock; local là default phát triển, sacompay profile vẫn dùng driver Oracle/baseline mới.
- [ ] Bổ sung kiểm tra artifact không chứa H2, fixture/key riêng, test launcher; production không import file local-private. Không đổi default local của người dùng để chỉ làm test xanh.
- [ ] Ghi đúng class/module/controller đang tồn tại, lệnh local và lệnh production có profile rõ ràng; không mô tả JAR hiện tại là standalone đã đủ adapter.
- [ ] Trong repo SacomPay, nối bốn port qua DTO/lib thật và kiểm application context có đủ bean, không wrapper chuyển tiếp trùng lặp. Contract lib nội bộ chưa được cấp nên bước này là gate bên tích hợp.
- [ ] Chốt mapping `VerifiedTransactionResult`: owner, transactionId, dữ liệu đã thực thi và liên kết draft/version phải có nguồn đáng tin; không suy từ callback Mobile để làm phép so sánh luôn đúng.
- [ ] Chạy `node --test scripts/runtime-config.test.mjs scripts/production-boundary.test.mjs` và test profile; kiểm startup assembly SacomPay trước khi đánh dấu P0 hoàn tất.

## Task 3: Bổ sung hai index FK bằng migration mới

**Files:**
- Create: `sacompay-chat-service/src/main/resources/db/liquibase/changelog/0003-reference-indexes.xml`
- Modify include only: `sacompay-chat-service/src/main/resources/db/liquibase/changelog/liquibase-changelog.xml`, `sacompay-chat-service/src/main/resources/db/liquibase/changelog/oracle/liquibase-changelog.xml`
- Test: `sacompay-chat-service/src/test/java/io/marketplace/services/chat/repository/FreshSchemaTest.java`, `LiquibaseMigrationTest.java`, `OracleBaselineSqlTest.java`
- Create: `docs/sql/chat-index-audit.sql` (chỉ SELECT inventory, constraint và trạng thái trigger).

**Interfaces:** Changeset mới `009-reference-indexes`, cùng logicalFilePath ở hai root, sau 008; tạo `ix_session_current_draft(current_draft_id)` và `ix_turn_user_message(chat_id,user_message_id)`. Không sửa hoặc tạo lại PK/unique/timeline/pending đã có.

- [ ] Thêm test metadata thứ tự cột của hai index, fresh install, legacy upgrade và chạy lại không tạo trùng; kiểm checksum changeset cũ không đổi.
- [ ] Chạy các test trên để thấy thiếu index.
- [ ] Thêm changeset và include. Với inventory đích khác chuẩn, HALT để đối chiếu trước, không MARK_RAN chỉ dựa tên index và không tự drop index của DBA.
- [ ] Chạy lại test migration/offline DDL; kiểm cả hai root, không trộn hai root trên cùng DB.
- [ ] Chuẩn bị audit SQL chỉ đọc cho DBA; không thêm index customerId/state/deadline hoặc DESC khi chưa có query/plan chứng minh nhu cầu.

## Task 4: Result đúng version hiện tại đọc thẳng draft

**Files:**
- Modify: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/repository/TransactionResultRepository.java`
- Test: `sacompay-chat-service/src/test/java/io/marketplace/services/chat/draft/DraftLifecycleTest.java`

**Interfaces:** Giữ `executedSnapshot(chatId, customerId, draftId, executedVersion): DraftView` và `TransactionResultService.sync(...)` không đổi.

- [ ] Thêm test gọi result của current PENDING_CONFIRM version không load ChatMessageEntity trước hoặc sau upstream lookup; vẫn trả receipt/replay giống hiện tại.
- [ ] Bổ sung/giữ test version cũ, version không tồn tại, callback sau đóng phiên, sửa phiếu trong lookup và không ghi đè active draft khác.
- [ ] Dùng chính draft row đã tải: nếu row.version khớp executedVersion và state PENDING_CONFIRM, dựng snapshot typed từ state hiện tại; các trường hợp còn lại dùng đường snapshot lịch sử hiện có và giữ mã lỗi.
- [ ] Chạy `DraftLifecycleTest,JpaPersistenceTest`. Giữ kiểm chứng giao dịch ngoài transaction và dùng approved snapshot đã chụp trước lookup; không đọc lại một phiếu mới để thay thế snapshot đã duyệt.
- [ ] Đo đường callback version cũ trên dữ liệu dài ở Task 7. Nếu không đạt ngân sách, mở thay đổi riêng metadata draftId/version có index trên chat_message; không coi hai index FK là đã giải quyết vòng quét CLOB.

## Task 5: Chặn body quá lớn trước khi parse JSON

**Files:**
- Modify: `api/advice/ChatRequestBodyAdvice.java`, `config/ChatConfiguration.java`, `common/constant/ChatProtocol.java` trong Java base package hiện tại.
- Modify: `sacompay-chat-service/src/main/resources/application.yml`
- Test: `sacompay-chat-service/src/test/java/io/marketplace/services/chat/controller/InboundMessageTest.java`
- Update limits/error documentation: `docs/team-contract.md`, `contracts/chat-error-codes.json`, và mô tả response 413 trong `sacompay-chat-service/src/main/resources/static/api.yaml` (export lại snapshot; không đổi schema).

**Interfaces:** Thêm config nội bộ `chat.request-max-bytes`, mặc định 4194304 byte; không thêm field vào request/response. Image decoded limit vẫn là 2097152 byte theo config hiện hành. Tổng body quá lớn dùng mã HTTP chung sẵn có `ErrorCode.httpError(413)` = `013.S01.413.00`; giữ riêng `IMAGE_TOO_LARGE` cho ảnh vượt decoded limit, không đổi mã lỗi hiện có.

- [ ] Thêm test JSON vượt tổng limit với Content-Length và với stream không có header này: 413/envelope chuẩn trước start turn, không gọi AI/storage, không ghi DB.
- [ ] Thêm test request ảnh hợp lệ đúng 2 MiB vẫn qua giới hạn envelope, JSON malformed nhỏ vẫn 400, retry bỏ field khác null vẫn giữ hash như cũ.
- [ ] Thay readAllBytes bằng đọc có giới hạn trước parse; Content-Length chỉ là kiểm tra sớm, không phải nguồn duy nhất. Giữ strict raw type/unknown field và generated model validation.
- [ ] Chạy `InboundMessageTest,ErrorContractTest` cùng test hash/retry hiện có; đồng bộ giới hạn body gateway ở bản triển khai.

## Task 6: Log, deadline và các tính năng tùy chọn

**Files:**
- Modify: `client/ai/AiHttpClient.java`, `service/ChatService.java`, `common/exception/ApiExceptionHandler.java`
- Review: `config/ClientConfiguration.java`, `config/ChatConfiguration.java`, `service/ImageStorageService.java`, `service/cache/TwoLevelCacheService.java`
- Test: `client/ai/AiClientTest.java`, `controller/ChatMessageTest.java`, `service/ImageStorageServiceTest.java` trong src/test Java base package.
- Modify: `docs/local-image-storage.md`, `docs/cache-service.md`.

**Interfaces:** Giữ nguyên message/error envelope và policy upload lỗi. Logging dùng traceId/turnId/requestId/stage/duration/outcome; không chứa raw response, key, base64, số tài khoản hoặc tên khách. Không đổi policy tiếp quản lượt.

- [ ] Thêm test log không chứa payload AI nhạy cảm và vẫn có requestId; giữ test lỗi AI/banking không làm sai phiếu hoặc ghi trùng.
- [ ] Thay dump response DEBUG bằng thông tin điều phối/timing cần thiết; nối log lỗi persistence và request trace theo common. Không thêm một framework tracing riêng khi SacomPay đã có.
- [ ] Dùng timeout của các client/lib thực để lập ngân sách tổng dưới turn deadline; kiểm bằng stub chậm và thu SQL/lock wait trên Oracle, không tăng deadline vô hạn hay bỏ fencing. Mọi giá trị timeout/pool phải lấy cấu hình triển khai.
- [ ] Nếu storage tắt, xác nhận không submit tác vụ; nếu bật production, yêu cầu storage dùng chung/disk bền vững, timeout và giới hạn I/O, chính sách dọn file. Giữ triển khai local chỉ cho kiểm thử nếu chưa có storage thật.
- [ ] Giữ cache tắt/chưa áp dụng nghiệp vụ ở lần go-live này. Nếu có nhu cầu bật sau, phải có namespace, timeout Redis và test hai instance về stale L1; không cache ownership/version/balance/transaction state.
- [ ] Ghi runbook PENDING: retry giữ ID/payload, takeover sau deadline, worker cũ không ghi được, hoặc đóng phiên theo API hiện hành. Không tự thêm sweeper/Redis lock.

## Task 7: Tinh gọn lần cuối và gate Oracle/UAT

**Files:**
- Modify after coverage: `feature/transfer/TransferProcessor.java`, `feature/topup/TopupProcessor.java`; giữ `service/validation/DraftActions.java` và validation trước khi ghi EDIT_DRAFT tại `ChatTurnRepository`.
- Modify: `docs/service-build.md`, `docs/feature-architecture.md`, `docs/project-structure.md`, `docs/oracle-migration-handoff.md`, `scripts/check.ps1`.
- Create: `sacompay-chat-service/src/test/java/io/marketplace/services/chat/repository/OraclePersistenceIT.java`
- Modify opt-in integration profile: `sacompay-chat-service/pom.xml`.

**Interfaces:** Oracle IT dùng riêng `CHAT_TEST_ORACLE_URL/USER/PASSWORD` và schema kiểm thử đã được chỉ định, không fallback sang H2 hoặc ORACLE_URL của app. Failsafe chỉ chạy khi chọn Maven profile `oracle-it`; test thường vẫn H2.

- [ ] Giữ test invalid PATCH từ boundary API; bỏ lần validateChanges trùng ở processor sau khi startEdit đã xác minh đúng task/changes. Không gộp hai feature thành base class hoặc xóa check missing/policy.
- [ ] Sửa docs chỉ còn tên/class/entrypoint thực, không nhắc controller/StoredChatJson/JWT đã xóa như đang chạy. Cho check script chạy cả Maven verify và các contract/Postman test cần bàn giao.
- [ ] Oracle IT kiểm database product thật là Oracle, schema riêng, baseline + restart + trigger COMPLETE/replay, transaction CLOB, cursor/ownership/retry/CAS/fencing/callback cạnh tranh; tuyệt đối không drop/reset schema dùng chung.
- [ ] Chạy audit/SQL runtime plan theo review trên tập dữ liệu tổng hợp; ghi SQL ID, actual rows, buffer gets và lock wait trước/sau index, không kết luận từ tên index hoặc H2 EXPLAIN.
- [ ] Chạy đủ gate tự động dưới đây và UAT qua adapter/common thật. Ghi rõ gate nào chưa có hạ tầng/contract, không gắn nhãn production-ready chỉ vì Maven xanh.

## Lệnh kiểm chứng

Từ gốc repo, dùng JDK 21 và output riêng, không compile vào target IntelliJ:

```powershell
./scripts/mvn.ps1 '-Dservice.build.directory=E:/IT-project/sami/.local/go-live-check' verify
node --test scripts/runtime-config.test.mjs scripts/project-layout.test.mjs scripts/production-boundary.test.mjs scripts/postman-message-id.test.mjs scripts/postman-mobile-mapping.test.mjs scripts/postman-session.test.mjs scripts/error-codes.test.mjs scripts/generate-ai-postman.test.mjs
npm.cmd --prefix frontend test
```

Sau khi Task 7 đã thêm profile và có schema kiểm thử Oracle riêng:

```powershell
./scripts/mvn.ps1 '-Dservice.build.directory=E:/IT-project/sami/.local/go-live-oracle-check' -Poracle-it verify
```

Chỉ đánh dấu hoàn tất khi P0 được tích hợp thật, toàn bộ gate tự động xanh, hai index được kiểm trên Oracle và các case tranh chấp/callback UAT đạt. Không cam kết P95 khi chưa có tải/SLA mục tiêu và số đo Oracle/upstream thật.
