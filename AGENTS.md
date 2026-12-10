# SAMI ChatPay UTI01 — Ngữ cảnh và prompt triển khai cho Codex
## Commit và push — 10/12/2026

Theo yêu cầu chủ dự án, sau khi hoàn tất thay đổi và kiểm tra phù hợp, tự commit
và push lên remote của nhánh hiện hành. Không đưa credential hoặc file môi trường
cá nhân vào commit; không force push hoặc ghi đè thay đổi remote.

## Mobile báo kết quả giao dịch — 09/12/2026

Theo yêu cầu mới, POST result nhận requestId/executedVersion/transactionId/status
(SUCCEEDED hoặc FAILED), completedAt tùy chọn. Chat tin kết quả Mobile báo, không
tra cứu Transaction Service và không gọi AI. Giữ ownership, snapshot phiên bản đã
thực thi, unique transaction_key, hash/replay và bảo vệ phiếu mới/phiên đã đóng.
Tin kết quả lưu role TRANSFER_SYSTEM/TOPUP_SYSTEM; dùng trực tiếp model OpenAPI.
Đã bỏ TransactionResultClient, DTO xác minh và adapter lookup dự phòng.
Phần này thay các mô tả tra cứu/xác minh kết quả upstream bên dưới.


## Baseline schema SacomPay mới — 08/12/2026

Chủ dự án xác nhận schema đích mới, chưa dữ liệu. Profile sacompay dùng root
db/liquibase/changelog/oracle/liquibase-changelog.xml để tạo thẳng bốn bảng hiện tại,
không có seq/next_seq/image_failures/draft_json/bảng version legacy. Giữ nguyên
changelog/SQL/Java migration đã áp dụng; local/tests legacy vẫn chạy root cũ.
Không trộn hai entrypoint trên cùng DB; xem docs/oracle-migration-handoff.md.

## Tin tưởng upstream, dọn source — 08/12/2026

Theo yêu cầu mới, AI HTTP bind DTO trực tiếp, không custom tree-filter/coercion hay
Bean Validation response/kiểm lặp intent. Giữ HTTP/JSON/body rỗng/request_id,
ownership, idempotency/version và quy tắc nghiệp vụ. Không thêm lại validation
schema upstream chỉ vì test cũ hoặc tài liệu cũ còn mô tả. Java runtime viết tay
không dùng comment; migration đã áp dụng/generated code giữ nguyên. Xem
docs/trusted-upstream-cleanup.md.

## Ngữ cảnh AI đầy đủ — 08/12/2026

Chủ dự án đã yêu cầu bỏ BASIC và cấu hình chọn mode. Chat luôn gửi giá trị phiếu
được phép và tối đa hai lượt trước (scan tối đa 20 dòng). Không gửi lại ảnh cũ,
danh bạ/tài khoản nguồn/kết quả giao dịch. Không thêm schema DB hoặc đổi Mobile.
Xem docs/ai-context-modes.md; các mô tả hai mode trong plan cũ là lịch sử.
## Lưu trữ typed, không hỗ trợ dữ liệu legacy — 07/12/2026

Chủ dự án đã rollback việc nhóm apply/reply theo chức năng. Mỗi nghiệp vụ giữ
Processor, DraftUpdater, ReplyComposer, DraftState, AiFields trong cùng thư mục
feature/transfer hoặc feature/topup. MessageService vẫn chung ở common/i18n;
feature/shared chứa model workflow. Không tạo registry hoặc abstraction chỉ để gom file.

Phong cách lỗi đã chốt: throw trực tiếp tại nhánh kiểm tra; không tạo private
bad(key), error(status,code,key) hoặc helper chỉ trả về một exception. Giữ các
hàm kiểm tra có quy tắc thực sự và API exception chuẩn dùng chung. Không đổi mã
lỗi, message, showMessage/retryable chỉ để làm gọn code.

Quy hoạch lỗi: ErrorCode, ApiExceptionHandler (thay ApiErrors), ErrorResponses và
các exception nằm trong common/exception. Body advice nằm trong common/request.
Không có controller viết tay trong main; API controller do OpenAPI sinh giữ nguyên.

Theo yêu cầu tiếp theo, ba model workflow dùng chung TaskDraft, DraftProgress,
ProcessedTurn nằm trong feature/shared, không còn model ở source main. Model API
do OpenAPI sinh vẫn ở model/api trong generated-sources; không di chuyển chúng.

Cập nhật tích hợp client: processor gọi BankInfoClient.accounts và BeneClient.beneficiaries
trực tiếp. BankingData chỉ giữ directory/name inquiry/provider/policy, không chuyển
tiếp account/bene. DTO ngoài ở client/banking/response, bao gồm catalog/hạn mức nạp;
mock/data nằm trong src/test/.../client/banking/mock, không đưa vào JAR chính.
Chưa có thư viện core riêng trong workspace: các DTO/client là điểm nối để thay
bằng lib thật, không thêm wrapper hoặc mô tả rằng đã tích hợp core thật.

Cập nhật tiếp theo: bỏ TransferForm/TopupForm trung gian; missingFields và quy tắc
đủ dữ liệu nằm trực tiếp ở DraftState từng feature. Bỏ BeneficiaryChoice trùng
BeneficiaryOption; dùng model OpenAPI và deep copy khi tạo snapshot vì object có
setter. Hai feature giữ cùng 5 vai trò: Processor, DraftUpdater, ReplyComposer,
DraftState, AiFields. Các mô tả sáu vai trò/Form phía dưới là lịch sử.

Chủ dự án xác nhận chưa go-live, chưa có dữ liệu cần giữ tương thích và yêu cầu
bỏ parser lịch sử cũ. Phần này ưu tiên hơn các mô tả tương thích ở dưới.
`ChatMapper` đọc thẳng ChatMessage/SendResponse từ CLOB, loại phiếu lấy từ cột
`transfer_draft.task_type` rồi bind vào state tương ứng. Không dò key snake/camel,
blocks, active_draft hoặc khôi phục snapshot/ID cũ. Metadata ID/thời gian lấy từ
entity; chuẩn hóa snapshot qua getter/setter typed. Không thay contract Mobile/AI,
hash retry, schema hoặc changeset đã áp dụng. Không tự xóa/reset DB local.

## Lưu ảnh local — 05/12/2026

Cập nhật tiếp theo đã duyệt: chỉ IMAGE chạy upload nền song song với AI trên
request thread, join trước finish. TEXT không submit tác vụ. USER attachment.url
được ghi cùng SAMI/replay trong transaction cuối sau fencing. GET URL có kiểm chủ
phiên đang mở, trả PNG/JPEG no-store. Upload timeout mặc định 5s, tối đa nửa turn
budget; upload lỗi không áp dụng thay đổi phiếu AI, AI lỗi vẫn giữ upload/URL.
Không backfill ảnh cũ. Phần này thay mô tả tuần tự/không có API tải ảnh bên dưới.

Chủ dự án yêu cầu lưu ảnh gốc trên máy đồng thời gửi ảnh sang AI. ChatService gọi
ImageStorageClient sau start/replay và trước AI, ngoài transaction DB. Adapter
LocalImageStorageClient lưu dưới chat.storage.directory, mặc định .local/uploads
tính từ working directory; IMAGE_STORAGE_DIRECTORY có thể đặt đường dẫn tuyệt đối.
File dùng chatId/clientMessageId chuẩn UUID, PNG/JPEG gốc, atomic write; không QR
fallback/resize. DB và response vẫn chỉ có metadata attachment, không Base64 hoặc
đường dẫn local. Retry COMPLETE không ghi file/gọi AI lại. Chưa thêm API tải ảnh,
retention hoặc render ảnh lịch sử. Xem docs/local-image-storage.md. Chỉ dẫn này
thay phần cũ nói không lưu ảnh; MCP tạm dừng theo yêu cầu để quay lại source.

## Handoff dùng chung với ChatGPT cá nhân — 05/12/2026

Khi người dùng nói “cập nhật handoff”, cập nhật đúng `shared-context/handoff.md`:
chạy `node tools/handoff-mcp/update-handoff.mjs` để lấy Git thực tế, rồi cập nhật
phần công việc, test và bước tiếp theo theo bằng chứng. Giữ các quyết định còn
hiệu lực và mã kiểm tra MCP đang dùng; ghi “chưa xác nhận” cho mục chưa biết.
Không lấy token, `.env`, log khách hàng hay transcript Codex vào handoff.
Chỉ file handoff được MCP chia sẻ; thư mục shared-context bị ignore khỏi Git.
Đọc hướng dẫn `tools/handoff-mcp/README.md` khi kết nối/khởi động lại tunnel.
Không đánh dấu MCP end-to-end hoàn tất bằng test local: phải có hai lần ChatGPT
gọi `get_handoff()` và đọc đúng mã, với mã thứ hai được đổi local sau lần đầu.

## Cập nhật API ngày 02/12/2026

Theo yêu cầu mới của chủ dự án: POST messages chỉ TEXT/IMAGE qua AI; ACTION/action
bị từ chối. Sửa form và chọn Bene/mệnh giá dùng PATCH /chats/{chatId}/drafts/{draftId},
requestId/version/changes, một SAMI và không USER. POST .../result nhận requestId,
executedVersion/transactionId, xác minh qua TransactionResultClient, không gọi AI.
Chưa có contract upstream thật: adapter mặc định trả RESULT_LOOKUP_UNAVAILABLE.
Giữ bốn bảng; migration 007 thêm operation và transaction_key, USER nullable chỉ
cho EDIT_DRAFT/UPDATE_RESULT. Kết quả cuối không ghi đè phiếu mới, callback được
nhận cho phiên đã đóng mà không mở lại. Tham chiếu docs/draft-lifecycle-design.md.

## Quy tắc ID tin nhắn ngày 01/12/2026

Request giữ clientMessageId là UUID chuẩn viết thường; USER.messageId bằng UUID
đó, response bỏ clientMessageId. SAMI dùng UUID server. FE merge/pending theo
messageId. DB mới dùng PK chat_message(chat_id,message_id), FK lượt cùng phiên;
chat_turn.user_message_id giữ liên kết vật lý cho dữ liệu cũ. StoredChatJson chuẩn
hóa ID công khai khi đọc, không ghi lại JSON. Cursor giữ ID dòng gốc cho lịch sử
cũ. Liquibase 006 bổ sung, không sửa changeset đã áp dụng. Xem docs/user-message-id.md.

## Thử nghiệm hiện hành ngày 30/11/2026

Chủ dự án yêu cầu commit trạng thái cũ rồi bỏ bộ đếm thứ tự khỏi DB/response.
Checkpoint là `1de55ca` trên main. Source thử nghiệm dùng `(createdAt,messageId)`;
Liquibase 005 chuyển sang cặp thời gian/ID, chuẩn hóa thứ tự
dữ liệu cũ trước khi bỏ cột. Không sửa changeset đã áp dụng. Hai transaction ngắn,
khóa phiên, chống trùng và fencing giữ nguyên. Chỉ kiểm thử bằng DB/cổng riêng,
DB H2 local đã được nâng cấp sau sao lưu theo yêu cầu start lại tiếp theo của chủ
dự án; chưa thay contract đã công bố trên Confluence. Oracle chưa kiểm thử thực tế.
Xem `docs/superpowers/plans/2026-11-30-message-timeline.md`. Phần này ưu tiên hơn
các mô tả thứ tự cũ bên dưới.

## Phạm vi hiện hành — chốt với chủ dự án ngày 26/11/2026

**Cập nhật 03/12/2026:** `main` chỉ dùng AI Azure theo API nghiệp vụ hiện có.
Adapter/cấu hình Ollama đã giữ ở nhánh `feature/ollama-support` (56023c9).
Các mô tả đa provider bên dưới là lịch sử; không đưa local model trở lại main.
Đối chiếu contract: `docs/azure-contract-review.md`.

**Cập nhật 02/12/2026:** tin tưởng contract typed của AI/banking. Không kiểm chứng lại
evidence/OCR hoặc parse lại amount đã trích xuất; không kiểm schema/metadata và định
dạng từng field upstream lần nữa. Giữ requestId correlation, HTTP/JSON lỗi, quyền
chủ phiên, chống trùng và các quy tắc form/tra tên/phí/số dư/hạn mức. Chỉ dẫn này
thay thế yêu cầu kiểm chứng ứng viên trong các phần cũ bên dưới.

**Mở rộng UI đã duyệt:** khi thiếu dữ liệu, React hiển thị hướng dẫn từ
missing_fields; khi POST mới trả phiếu PENDING_CONFIRM hợp lệ, tự mở màn xác
nhận demo tương ứng chuyển tiền/nạp điện thoại. Có thể quay lại chat để sửa;
history/replay không tự mở lại cùng phiên bản. Xác nhận chỉ ghi nhận trên UI,
không gọi API thực thi, không MFA và không mô phỏng tiền đã chuyển thành công.

Phần này thay thế các chỉ dẫn cũ bên dưới khi có khác biệt. Chủ dự án yêu cầu
happy case đơn giản cho **chuyển tiền và nạp điện thoại**, có text/ảnh, bổ sung
thông tin, sửa bằng form, lịch sử và retry cơ bản. Mốc kết thúc vẫn là phiếu
kiểm tra, chưa có giao dịch thật/MFA.

- Mọi text/ảnh gọi AI một lần; ACTION sửa form xử lý tại Chat. Gửi ảnh gốc trực
  tiếp cho AI, không giải mã QR cục bộ, không QR fallback, không kho ảnh tạm.
  AI Azure trả QR đã đọc qua `image.qr_transfer`; Chat kiểm kiểu, ngân hàng và
  tra tên chính thức. AI lỗi giữ nguyên phiếu và trả tin nhắn lỗi.
- Bỏ gợi ý tiền, danh sách chọn nhiều ứng viên, suy luận phản đối/sửa sai phức
  tạp, phase, blocks, active_draft và bộ đếm ảnh lỗi. Trùng ứng viên thì hỏi nhập
  rõ hơn; sửa giá trị chính xác qua form. Không tái tạo các thành phần đã bỏ.
- POST gửi tin trả `{chat_id, messages:[user,sami]}`. Mỗi tin có ID,
  role, thời gian, text; tin Sami có `draft` là snapshot typed hoặc null.
  Mở phiên thêm `config`; lịch sử giữ `{items,next_cursor,has_more}`.
  FE append/prepend và merge theo ID. Tin Sami mới nhất quyết định phiếu hiện tại.
- `TransferForm` và `MobileTopupForm` định nghĩa rõ dữ liệu/ô thiếu;
  `UnderstandResponse` → `AiIntentMapper` → DTO theo intent → processor →
  `DraftView`. Payload nghiệp vụ dùng DTO/record, không dùng Map không định kiểu.
- Azure mặc định; Ollama vẫn là lựa chọn trong YAML. Không AI mock runtime.
  Key chỉ ở biến môi trường/file bị ignore, không đưa vào source hoặc React.
  Postman có environment riêng điền key, nằm trong thư mục postman và bị ignore.
- JPA/Liquibase, bốn bảng và dữ liệu cũ được giữ. Hai transaction ngắn, unique
  chat/client ID, payload hash, attempt/base/version bảo vệ replay và worker muộn.
  Không Redis/distributed lock. Không giữ transaction qua HTTP AI/banking.
  Cột lịch sử đã bỏ khỏi entity không cần xóa vật lý khi chưa có nhu cầu migration.
- Tương thích JSON lịch sử/replay cũ chỉ ở `StoredChatJson`, không ghi lại dữ liệu
  khi đọc. Không xóa hay sửa changelog Liquibase đã áp dụng.
- Làm việc trên main theo yêu cầu trước đó, không tự tạo thêm nhánh/worktree.
  Khi kiểm thử dùng cổng/DB riêng, không dừng IntelliJ của người dùng.

Thiết kế hiện hành: [luồng source](docs/typed-chat-flow.md),
[contract](docs/team-contract.md), [Postman](postman/README.md).

Tách BankInfo/Bene ngày 29/11/2026: processor phụ thuộc `BankingData`;
adapter local/demo `Fixtures` gọi `BankInfoClient` cho nguồn tiền/số dư và
`BeneClient` cho danh bạ. Hai URL/key/timeout độc lập, vẫn dùng contract mock;
chưa có contract thật. Directory/Name Inquiry giữ ở `BankingClient` cũ.
Xem [tích hợp BankInfo/Bene](docs/bankinfo-bene.md).

## Ngữ cảnh và tài liệu tham chiếu trước khi tinh gọn

Build công khai ngày 30/11/2026: Spring Boot 4.1.1, Java 21, Spring AI 2.0.3,
springdoc 3.1.1, Jackson 3; H2 local giữ 2.3.232 để tương thích DB/test cũ.
OpenAPI-first: `static/api.yaml` là nguồn chính; Maven sinh controller/delegate/model
vào `target/generated-sources/openapi/src/main/java`. Không sửa Java sinh tự động.
`ChatApiDelegateImpl`/`DemoApiDelegateImpl` nối vào service hiện hành; advice giữ JSON
gốc/hash và kiểm field trước bind. Swagger UI đọc `/api.yaml`.
Metadata `api.*` lấy từ POM qua resource được filter riêng. Không có starter
nội bộ hoặc dependency bảo mật Sacombank. Xem [build](docs/service-build.md).
Khi IDE đang compile `target`, test với `-Dservice.build.directory=<output riêng>`.

UI chuyển tiền ngày 30/11/2026: không render phiếu/form chuyển tiền trong chat.
Thiếu field thì nhắn/hướng dẫn bổ sung; đủ thông tin thì mở màn xác nhận chuyển
tiền hiện có. Sửa và retry ở màn nghiệp vụ. Phiếu nạp điện thoại giữ UI hiện hành.

## Nhiệm vụ

Bạn đang làm việc trong repo của **SacomPay**. Hãy triển khai demo SAMI ChatPay cho phần **Chat Service**. Dùng **React thay Mobile**, **Java 21 và Spring Boot** cho Chat Service, **Oracle** cho dữ liệu nghiệp vụ, **chat_turn và khóa dòng session trong DB** để điều phối lượt theo phiên và **Azure AI qua HTTP mặc định, có thể chọn Ollama local**. Hãy đọc chỉ dẫn repo, source, OpenAPI, fixture, dependency và migration hiện có rồi triển khai và chạy các kiểm tra khả dụng.

Mục tiêu demo là một luồng chạy thật từ UI đến phiếu chuyển tiền. Người dùng mở Sami, gửi tin hoặc ảnh VietQR, bổ sung dữ liệu qua nhiều lượt, xem phiếu và cuộn lên đọc tin cũ của cùng phiên. Mốc demo kết thúc ở phiếu đủ thông tin để khách kiểm tra. Fund Transfer, MFA, chuyển tiền thật, FAQ, bàn giao nhân viên, quay lại phiên đã đóng, lấy lại ảnh từ lịch sử thuộc các mốc sau.

## 1. Căn cứ và lựa chọn cho demo

- **Tài liệu nghiệp vụ:** BRD/UC-WOW-001 mô tả tầm nhìn LifePilot rộng hơn. SRS, Mapping và luồng một lượt chat mô tả trọng tâm kỹ thuật của demo là ChatPay.
- **Tài liệu đã đối chiếu:** SRS và SRS FE, SAS, Mapping mới, luồng một lượt chat, đặc tả AI, danh sách và các trang API Chat, tài liệu tích hợp App–Chat–AI, trang dữ liệu Chat Service và trang mã lỗi. Xem liên kết ở cuối file.
- **Quyết định từ cuộc trao đổi:** React tạm thay Mobile. HTTP request–response đồng bộ cho từng lượt. Dữ liệu trả về từ các service phụ thuộc dùng fixture demo. Giải mã VietQR, điều phối lượt, kiểm chứng, lưu tin và cập nhật phiếu thực hiện trong Chat Service. React append tin mới và prepend lịch sử khi cuộn lên.
- **Ưu tiên khi triển khai:** kiểm tra `AGENTS.md`, build, starter và parent POM, domain model, schema, cấu hình security, HTTP client và contract trong repo. Tái sử dụng những gì đã có. Các tên API, DTO và cấu trúc DB dưới đây chỉ là mặc định demo ở phần mà contract hiện hành chưa quy định. Ghi rõ các mặc định hoặc điểm lệch trong README.
- **Phạm vi kiểm chứng của handoff:** rà tài liệu Confluence đọc được. Trang thiết kế Service Chat cũ và Board/whiteboard không đọc được qua kết nối hiện tại. Các trang SIT/UAT có thân trống. Schema OpenAPI trong repo, fixture và môi trường chạy thực tế chưa được xác minh. Bảng DB cũ là tham chiếu, ưu tiên migration hiện hành.

## 2. Ai giữ trạng thái và ai làm gì

**Mock nghiệp vụ ngày 24/11/2026:** `banking-mock/server.mjs` phục vụ Account,
Beneficiary, Bank Directory và Name Inquiry qua HTTP cổng 8092. Chạy bằng
`scripts/start-banking-demo.ps1`; script này giữ nguyên cấu hình AI của startup
hiện có. `BANKING_BASE_URL` bật adapter `BankingClient` trong `Fixtures`; không
fallback sang fixture khi upstream báo lỗi. AI credential không gửi sang banking
mock. Xem docs/banking-mock.md và contracts/banking-mock.openapi.json.

**Lựa chọn AI ngày 24/11/2026:** cấu hình tập trung ở `chat.ai` trong
`sacompay-chat-service/src/main/resources/application.yml`; `provider` mặc định `azure`,
đổi trực tiếp trong YAML hoặc qua `AI_PROVIDER=ollama`. URL/key Azure và URL/model
Ollama tách riêng. `start-local.ps1` không ép provider/URL; file riêng
`.local/ai-remote.env` chỉ bổ sung `AI_BASE_URL`/`AI_INTERNAL_KEY` còn thiếu.
Profile `local`/`demo` chọn DB, độc lập với provider. `local` là mặc định khi
không chọn profile; cấu hình môi trường tách ở `application-local.yml` và
`application-demo.yml`. Local tự import key từ `.local/ai-remote.env` riêng khi
chạy main trong IDE. Không có AI mock lúc
chạy. Xem [cách chạy và giới hạn ảnh](docs/ai-providers.md).

**Chuẩn persistence đã chốt với chủ dự án ngày 18/11/2026:** dùng Spring Data JPA, entity và JpaRepository. **Chuẩn migration chốt ngày 19/11/2026:** dùng Liquibase quản lý schema; Hibernate chỉ validate. Giữ hai transaction ngắn, khóa phiên và điều kiện attempt/version khi ghi; không mở transaction xuyên lời gọi AI. Record/DTO AI dùng cho API, tách khỏi entity DB. Giữ dữ liệu khi tiếp nhận DB Flyway cũ; xem docs/database-liquibase.md.

**Schema tối giản chốt ngày 20/11/2026:** bốn bảng nghiệp vụ là chat_session, chat_message, chat_turn, transfer_draft. Session chỉ giữ current_draft_id; transfer_draft giữ một dòng hiện tại cho mỗi draft_id, version tăng khi sửa. Snapshot lịch sử nằm trong tin Sami, kết quả retry ở replay_json. Không dùng draft_json/draft_version trên session hoặc transfer_draft_version sau V3. Lượt dùng PENDING/COMPLETE/FAILED; fencing kiểm cả base_draft_id, base_version và attempt token. Tiếp quản chỉ khi base vẫn khớp; lượt FAILED trả TURN_FAILED, đóng phiên chuyển lượt PENDING thành FAILED. Lời chào là tin đầu tiên, không thay API response sáu field.

| Thành phần | Trách nhiệm |
|---|---|
| React demo | Mở/đóng popup, sinh ID tin do client, gửi text hoặc ảnh, render phản hồi theo `blocks[]`, retry và cuộn lên tải lịch sử. |
| Chat Service | Xác thực chủ phiên, giữ lịch sử và phiếu, giải mã VietQR, đối sánh danh bạ, kiểm chứng ứng viên AI, tra cứu tên người nhận, xác định phần còn thiếu, dựng response và lưu kết quả lượt. |
| AI provider | Azure mặc định nhận `POST /internal/ai/v1/understand`; Ollama local dùng native `POST /api/chat`. Adapter trả cùng intent, quan hệ với phiếu và dữ liệu trích xuất có bằng chứng. Mỗi request độc lập; không có AI mock lúc chạy. |
| Oracle | Nguồn dữ liệu chính cho phiên, tin nhắn, lượt, kết quả để replay, phiếu và phiên bản phiếu. |
| Điều phối lượt | Khóa dòng session trong transaction ngắn; chat_turn PENDING/attempt/deadline và version DB bảo vệ xử lý đồng thời, không dùng Redis hoặc local lease. |
| Kho ảnh tạm | Chat Service xử lý ảnh trong kho tạm có mã hóa theo SAS và xóa ảnh tạm khi lượt kết thúc. React hiển thị bản local trong phiên. |

Cho demo dùng adapter fixture riêng cho Account, Beneficiary, Bank Info và tra cứu tài khoản đích. Dùng tài khoản nguồn giả, một người nhận biệt danh “mẹ”, ca danh bạ trống, ca trùng biệt danh và lookup theo cặp `(bank_code, account_number)`. Tạo các fixture VietQR khớp với dữ liệu tra cứu. Cặp ngoài fixture trả kết quả không tìm thấy. Tách cấu hình mock vào profile demo để dễ đổi sang tích hợp thật. Dùng toàn bộ dữ liệu và thông tin xác thực giả lập.

## 3. API của Chat Service

Prefix demo `/sami/v1` theo tài liệu luồng. Dùng tên field chính thức khi OpenAPI trong repo đã xác định.

| Method và path | Hành vi |
|---|---|
| `POST /sami/v1/chats` | Mở phiên và trả định danh, lời chào hoặc cấu hình nếu contract có. |
| `POST /sami/v1/chats/{chatId}/messages` | Nhận `TEXT`, `IMAGE` hoặc `ACTION` được demo hỗ trợ. Trả response đã xử lý trên cùng request. |
| `GET /sami/v1/chats/{chatId}/messages?limit=20&before=<cursor>` | Đọc tin cũ của cùng phiên. Bỏ `before` ở trang đầu. Đây là bổ sung được yêu cầu cho demo. |
| `DELETE /sami/v1/chats/{chatId}` | Kết thúc phiên và dọn state UI. Áp dụng quy tắc phiên và response của repo. |

- POST text dùng `client_msg_id`, `type = TEXT`, `text` và `language` khi contract cần. Tài liệu cũ dùng `clientMessageId`. Khi có ảnh, gửi ảnh kèm text tùy chọn trong cùng lượt. Kiểm tra contract hiện có vì tài liệu có biến thể JSON/base64, upload ID và multipart. Nếu repo chưa có quy định, dùng JSON/base64 cho demo và ghi rõ giới hạn upload theo cấu hình.
- Response cho React có định danh lượt, phase, image_enabled, user_message và assistant_message. Nội dung chỉ nằm trong `assistant_message.blocks[]` như `text`, `transfer_draft`, `notice`, `option_list`; active_draft chỉ nằm trên tin Sami. Không lặp blocks, active_draft hay draft_status ở cấp ngoài. Phiếu có định danh, phiên bản, ô còn thiếu và nội dung để khách kiểm tra. Sử dụng ID tin server ổn định cho cả POST và GET, giữ liên hệ giữa tin khách và `client_msg_id`. Replay cũ được chuẩn hóa theo response này khi đọc; không sửa dữ liệu đã lưu.
- Khi xử lý `ACTION` như chọn người nhận trong demo, Chat xác minh option ref thuộc phiên, phiếu và phiên bản hiện tại. React hiển thị phản hồi Chat tiếp theo. Nút xác nhận giao dịch thật nằm ngoài demo.
- Kiểm tra quyền truy cập phiên ở mọi endpoint. Dùng cơ chế xác thực sẵn có. Nếu repo chưa có, cách xác thực local chỉ nằm trong profile demo và phải phân biệt được hai chủ phiên để kiểm thử cách ly.

### Lịch sử theo cursor

GET đọc Oracle, dùng keyset pagination. Dùng cặp `(created_at, message_id)` làm thứ tự ổn định trong phiên. Truy vấn lấy tin mới nhất trước, giới hạn `limit + 1` để xác định `has_more`, rồi trả `items` theo thứ tự cũ → mới. Cursor biểu diễn tin cũ nhất đã trả và gắn với đúng `chatId`. BE kiểm tra cursor sai định dạng hoặc sai phiên. Hết trang trả `next_cursor = null` và `has_more = false`. Mỗi item chứa ID tin, vai trò, thời điểm và nội dung để render. Tin khách có mã tin client khi có dữ liệu. Tin Sami trả các block đã lưu. Dùng index phù hợp với trường lọc và sắp xếp của repo.

### React

- Khi gửi, sinh `client_msg_id` một lần rồi append tin khách với trạng thái đang gửi. Khi POST trả kết quả, ghép tin khách theo ID client và ghép phản hồi Sami theo ID server.
- Retry cùng lượt giữ nguyên ID và payload. Lượt đang xử lý giữ trạng thái chờ khi nhận `409` theo contract. Khi tải lịch sử, merge theo ID server để tin trong POST và GET chỉ hiển thị một lần.
- Khi cuộn lên và còn trang, lấy `next_cursor` rồi prepend tin cũ. Giữ vị trí cuộn. Bỏ qua response muộn nếu UI đã đổi hoặc đóng phiên.
- Với ảnh, React hiển thị bản local trong phiên. Lịch sử có thể hiện dấu đính kèm nếu BE lưu metadata. Ảnh gốc trong kho tạm hết vòng đời khi lượt kết thúc.

## 4. Luồng gửi tin, chống trùng và khôi phục

1. Xác thực phiên và đầu vào. Dùng cặp `(chat_id, client_message_id)` làm khóa duy nhất của lượt, giữ namespace đúng chủ phiên. Nếu cùng ID với nội dung khác, xử lý theo policy idempotency của repo hoặc trả lỗi xung đột cho demo. Lượt hoàn tất thì trả lại response đã lưu.
2. Tuần tự hóa bằng khóa dòng session trong transaction nhận lượt. Một lượt PENDING chặn lượt mới trong cùng phiên; retry cùng ID đọc lại kết quả hoặc tiếp quản sau deadline có kiểm attempt/base/version. Không giữ khóa DB khi gọi AI, không dùng Redis/local lease.
3. Transaction ngắn đầu ghi tin khách và bản ghi lượt đang xử lý. Commit trước khi gọi AI hoặc tra cứu từ xa. Tải phiếu đang mở, dữ liệu mẫu và ngữ cảnh tối thiểu cho bước phân tích.
4. Chat xử lý action cục bộ hoặc phân tích text/ảnh theo phần dưới. Kiểm chứng dữ liệu, tra tên chính thức và xác định phần thiếu của phiếu. AI lỗi kỹ thuật thì lưu kết quả lỗi thích hợp và giữ phiếu nhất quán theo nhánh VietQR.
5. Transaction ngắn thứ hai lưu phản hồi Sami, phiên bản phiếu khi có thay đổi và kết quả dùng để replay. Kiểm ownership của lượt xử lý và phiên bản phiếu trước khi ghi. Commit xong mới phản hồi. Nếu AI chậm quá thời hạn khóa, lượt cũ vẫn phải qua kiểm tra phiên bản/ownership trước khi cập nhật.
6. Xử lý lượt treo do process chết giữa hai transaction. Dùng trạng thái/thời hạn nhận diện lượt cũ, chuyển trạng thái bằng cập nhật có điều kiện để một attempt duy nhất hoàn tất. Làm rõ behavior retry trong README và giữ idempotency cho các lượt đã hoàn tất.

Hai transaction là lựa chọn triển khai đề xuất. Oracle sở hữu kết quả và lịch sử. Mặc định demo một instance có thể dùng cơ chế tuần tự hóa phù hợp sẵn có, kèm kiểm tra trạng thái và phiên bản ở Oracle.

## 5. Text, danh bạ và VietQR

### Text

- “Chuyển mẹ tiền chợ” tạo phiếu mới, Chat tìm biệt danh “mẹ” cục bộ. Một kết quả hợp lệ thì lấy ngân hàng và STK, lookup lấy tên chính thức. Nếu thiếu tiền thì hỏi “Bạn muốn chuyển bao nhiêu?”.
- “500k” ở lượt sau dùng cùng chatId. Gửi phiếu đang mở và câu hỏi trước để AI trả `relation = continue`, `change_type = fill`, ứng viên `500000` với bằng chứng `500k`. Chat dùng AmountParser kiểm bằng chứng trước khi cập nhật chính phiếu đó.
- Danh bạ trống hoặc thiếu người nhận thì giữ các ô đã xác định, hỏi theo thứ tự **ngân hàng → STK → số tiền**. VietQR hoặc ngân hàng + STK là đường đi cho tài khoản mới. Trùng biệt danh thì trả danh sách chọn.
- Các ứng viên text/OCR cần bằng chứng khớp nguồn, chuẩn hóa và kiểm kiểu. Tên người nhận chính thức lấy từ lookup. Dùng kiểu chuỗi cho STK để giữ số 0 đầu. Dùng số nguyên đơn vị VND cho tiền, `null` cho số tiền chưa có.

### VietQR và ảnh

1. React chọn hoặc chụp ảnh rồi gửi lên Chat. Chat kiểm media type và kích thước, xử lý bằng bộ giải mã trong repo hoặc thư viện đã có, xác minh payload là VietQR chuyển tiền hợp lệ. Dùng ảnh fixture chứa mã thật cho kiểm thử. Tái sử dụng mã định danh ngân hàng và parser của dự án nếu có.
2. VietQR có số tiền hợp lệ thì điền ngân hàng, STK và số tiền, tra tên người nhận rồi trả phiếu khi đủ điều kiện. VietQR thiếu số tiền thì dùng số tiền đã kiểm chứng từ text kèm theo, nếu vẫn thiếu thì hỏi ở lượt sau. VietQR động và text khác số tiền là ca xung đột cần bám contract chính thức. Với demo, trả trạng thái yêu cầu khách kiểm tra khi chưa có quy tắc thống nhất cho ca lệch.
3. Theo Mapping và tài liệu luồng mới, VietQR hợp lệ vẫn dựng được phiếu từ dữ liệu QR nếu AI đọc ảnh lỗi hoặc timeout. Theo yêu cầu chủ dự án ngày 23/11/2026, mọi lượt IMAGE được chấp nhận, kể cả QR đủ dữ liệu và không có text, đều phải gọi AI trước khi dựng phiếu; không bỏ qua AI. Chat vẫn giải mã/kiểm chứng QR và chỉ fallback sau khi đã thử gọi AI. Với text kèm ảnh mà cần hiểu ý thêm, giữ deadline và chỉ dùng trường đã xác minh khi fallback. Ảnh không đọc được mà chẳng có QR hợp lệ thì trả thông báo theo contract.
4. Với ảnh có chữ nhưng thiếu QR, gửi ảnh sang provider AI đã chọn để phân tích. Chat kiểm bằng chứng trước khi điền. Ollama gửi base64 qua `images[]`; model mặc định `qwen2.5:3b` chỉ xử lý text, cần model vision để đọc ảnh thường. VietQR hợp lệ vẫn có thể fallback sau khi đã thử gọi AI. Ảnh không liên quan được xử lý theo trạng thái ảnh trong contract. Giọng nói từ Mobile là text do app đã chuyển đổi. API AI nhận text hoặc ảnh.

## 6. Azure AI mặc định và Ollama local (chốt ngày 24/11/2026)

- Azure gọi `POST /internal/ai/v1/understand`, là API nghiệp vụ hiện có, không phải Azure OpenAI. `AI_INTERNAL_KEY` bắt buộc qua môi trường hoặc file riêng bị ignore; Java fail-fast nếu chọn Azure mà thiếu key. Endpoint/provider mặc định lấy từ YAML. Không triển khai hoặc khởi động server AI mock; stub chỉ tồn tại trong kiểm thử Java.
- Ollama gọi native `POST /api/chat` tại `OLLAMA_BASE_URL` (mặc định `http://127.0.0.1:11434`), model `OLLAMA_MODEL` (mặc định `qwen2.5:3b`). Adapter chuyển kết quả sang contract nghiệp vụ, giữ bước kiểm schema/evidence tại Chat. Không yêu cầu hoặc gửi key Azure sang Ollama. Compose dùng `http://host.docker.internal:11434` để truy cập Ollama trên host; có thể override URL. Không tự đổi provider khi AI lỗi.
- Request tối thiểu dùng `request_id`, `turn_id`, `intents_enabled`, `message`; dùng `schema_version`, `language`, `task_state`, `history` theo contract. Ảnh mới có thể chứa `image_id`, `media_type`, `data_base64` và QR do Chat giải mã theo schema. Chỉ gửi ngữ cảnh được phép. Danh bạ và lịch sử chuyển tiền giữ ở Chat. JWT, mã khách, STK nguồn và dữ liệu tài chính riêng giữ ngoài payload AI.
- Response dùng `intent`, `relation`, `change_type`, `fields` và `meta` theo schema. Mỗi ứng viên có `value`, `evidence`, `from`. Thêm fixture cho lượt mới, lượt bổ sung 500k phụ thuộc `task_state`, unknown và timeout/lỗi HTTP.
- Nếu có `contracts/ai-service.openapi.json` và `contracts/fixtures/understand/`, lấy chúng làm chuẩn. Đặc tả mô tả AI từ chối trường request lạ. Kiểm tra chính xác schema trước khi gửi `account_ref` hoặc `beneficiary_ref` ở phần phiếu.
- Ba API AI theo kiến trúc là `/understand` để phân tích lượt, `/answer` để soạn từ đoạn dữ liệu đã cấp và `/summarize` để tóm tắt. Demo chỉ cần `/understand`.
- Mốc tài liệu cho một lời gọi AI là ngân sách AI 15s, Chat chờ 17s, gateway từ 20s. Mục tiêu P95 riêng `/understand` là 1,5s text và 4,5s ảnh. Dùng timeout cấu hình được và test timeout ngắn riêng cho mock. Đây là mốc tài liệu, chưa có số đo mới cho demo.

## 7. Điểm lệch giữa các tài liệu

| Điểm | Cách xử lý trong demo |
|---|---|
| `client_msg_id` / `clientMessageId`, `blocks[]`, upload ảnh | Khớp contract trong repo. Nếu thiếu contract, công bố hình dạng demo theo phần 3. |
| Đếm ứng viên mơ hồ | Mapping §3.4/§9.1 đếm trước kiểm chứng, tài liệu luồng 11/11 mô tả đếm sau. Với nhiều giá trị khác nhau, demo giữ ô chưa xác định và yêu cầu chọn/nhập lại. Chỉ hiển thị ứng viên qua kiểm chứng. |
| Ảnh TIMEOUT/ERROR khi có VietQR | Demo dùng fallback theo Mapping và luồng mới. Đặc tả AI vẫn còn mô tả lỗi cả lượt. Kiểm thử riêng cả QR hợp lệ và ảnh thường. |
| Danh bạ và tham chiếu AI | Chat đối sánh cục bộ theo đặc tả AI ngày 11/11. Các ví dụ từ tài liệu khác có biến thể. Schema đang dùng quyết định field wire. |
| Ai gọi Fund Transfer và lấy kết quả | SRS/SAS mô tả Mobile mang lệnh đã ký sang Fund Transfer và làm MFA. Mapping có đoạn đặt lời gọi ở Chat. Để mở khi tích hợp thật. |
| `account.inquiry` | SAS và các tài liệu hỏi đáp có mô tả khác nhau về dữ liệu riêng. Luồng này thuộc mốc sau và cần được xác nhận trước khi nối AI. |

## 8. Thứ tự làm và tiêu chí bàn giao

1. Kiểm tra repo và chọn đường chạy local. Làm mở phiên, nhắn text qua React, nối Azure AI qua HTTP và ghi Oracle.
2. Chạy luồng “chuyển mẹ tiền chợ” → “500k”, phát hiện cùng phiếu được cập nhật đúng. Thêm danh bạ trống, trùng biệt danh và lookup không tìm thấy bằng fixture.
3. Chạy retry sau khi POST đã commit nhưng client mất response. Cùng `client_msg_id` chỉ tạo một lượt, một phản hồi và một lần cập nhật phiếu. Thử request đồng thời, AI lỗi và lượt cũ đến muộn.
4. Chạy append/prepend. Dùng `limit=2` để kiểm tra nhiều trang, timestamps trùng nhau, tin mới xen giữa hai lần tải, cursor sai phiên và cách ly người dùng.
5. Chạy VietQR có tiền, thiếu tiền, thiếu tiền kèm text, và VietQR hợp lệ khi AI lỗi. Kiểm tra ảnh thường hoặc không đọc được theo phạm vi mock đã triển khai. Kiểm tra file tạm được dọn cả khi xử lý thành công lẫn lỗi.
6. Bàn giao source, API/fixture và migration theo quy ước repo, README có lệnh khởi động từng phần và curl tối thiểu để mở phiên, gửi hai lượt, retry và đọc cursor. Ghi các lệnh build/test thực sự đã chạy, kết quả, giả định và phần còn phụ thuộc hạ tầng.

## Tài liệu đối chiếu

- [Luồng xử lý một lượt chat](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2517860397)
- [Mapping App ↔ Chat ↔ AI](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500788329)
- [Đặc tả Service AI](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624558)
- [SAS và vòng đời dữ liệu](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624528)
- [SRS UTI01](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2122383948) và [SRS xử lý FE](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2480898317)
- [Danh sách API](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2122383966) và [Giải pháp tích hợp App–Chat–AI](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2494103553)
- [BRD UTI01](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2122383930) và [UC-WOW-001](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2129788979)
- [Bảng dữ liệu Chat Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2487681027) và [Mã lỗi Chat Service](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2484535456)

## Mở rộng nạp điện thoại ngày 24/11/2026

Phạm vi đã duyệt: text/ACTION tới phiếu kiểm tra, không thực thi nạp/MFA. Azure nhận cả `transfer.domestic` và `mobile.topup`; mỗi lượt một lời gọi. `ChatTurnProcessor` điều phối, hai processor trả `ProcessedTurn`. Banking mock cung cấp thêm cấu hình mệnh giá/phí và hạn mức. Bốn bảng giữ nguyên; Liquibase V4 thêm `transfer_draft.task_type` với default transfer. FE render block `topup_draft`; thay đổi đúng loại phiếu và version. Xem docs/mobile-topup.md và planning tương ứng.

## Bổ sung phạm vi ngày 01/12/2026

Chủ dự án đã duyệt lựa chọn người thụ hưởng khi thiếu/trùng người nhận và mệnh giá nạp. Đây là ngoại lệ mới thay cho quy tắc bỏ danh sách/gợi ý ở trên: dùng beneficiaryOptions, amountOptions/defaultAmount typed trong draft; default chỉ gợi ý, khách phải bấm. Theo sửa đổi tiếp theo, nút chọn hiện câu vào ô nhập rồi tự gửi TEXT qua AI như nhập tay; EDIT_DRAFT chỉ cho sửa phiếu trên màn nghiệp vụ. Không khôi phục blocks/SELECT_OPTION/form chat. Xem docs/draft-options.md.
