# Review Chat Service trước khi tích hợp SacomPay

Ngày review: 09/12/2026. Nhánh `main`, HEAD `3b87401`; có thay đổi chưa commit từ các lượt trước. Review áp dụng cho working tree hiện tại, gồm 147 file Java main, OpenAPI, persistence/migration, cấu hình, client, cache/storage và ranh giới với React/Postman. Không sửa source, schema hoặc contract trong lượt review này.

Kiến trúc chính có thể giữ: OpenAPI → delegate → service → orchestrator/handler → feature → client; bốn bảng JPA/Liquibase; hai transaction ngắn; khóa session và fencing theo attempt/base draft/version. Không cần thêm Spring State Machine, distributed lock, generic processor hoặc chia lại toàn bộ package để go-live.

## Kết quả kiểm chứng

| Kiểm tra đã chạy | Kết quả | Phạm vi chứng minh |
|---|---|---|
| Maven `verify`, Java 21, output `.local/go-live-review-build` | 336 test pass, 0 failure/error/skip; BUILD SUCCESS | Compile/generate OpenAPI, logic, H2, migration và format |
| React `npm --prefix frontend test` | 69 test pass | Unit test mapping, pending/retry và các luồng UI kiểm thử |
| 8 bộ script Node về contract/config/Postman/layout | 21/23 pass | Hai test cấu hình chưa đồng bộ, xem R08 |
| Oracle baseline | Sinh SQL offline Oracle 19; kiểm tra trên H2 | Chưa chứng minh DDL, trigger, lock hoặc execution plan trên Oracle thật |

Log local: `.local/go-live-review-build.log`, `.local/go-live-frontend-tests.log`, `.local/go-live-contract-tests.log`. Không gọi AI/ngân hàng production hoặc đo latency remote trong lượt này. Môi trường shell không có `ORACLE_URL/USER/PASSWORD`, không có listener local 1521; không khởi tạo hay sửa DB của người dùng.

## Phát hiện và thứ tự ưu tiên

P0 là điều kiện bắt buộc của bản tích hợp. P1 cần xử lý/kiểm chứng trước rollout. P2 có thể làm sau khi các điều kiện đó đã đạt.

| Mã | Ưu tiên | Bằng chứng trong source | Tác động và hướng xử lý |
|---|---|---|---|
| R01 | P0 | `ContextUtils.java:27–36`, `RequestContextFilter.java:57–63,96–98`, `ChatProtocol.java:8–9` | Thiếu context xác thực vẫn dùng customer giả dùng chung. Đây là placeholder đã được duyệt cho local, chưa phải ranh giới danh tính production. Bản SacomPay phải lấy context đã xác thực từ common và từ chối khi thiếu customerId; giữ dữ liệu giả trong test. Không thêm lại bộ xác thực JWT riêng của Chat. Kiểm tra thứ tự filter common trước filter Chat. |
| R02 | P0 | Các interface `BankInfoClient`, `BeneClient`, `BankingData`, `TransactionResultClient`; implementation nghiệp vụ hiện nằm ở test. `application.yml:5`, `application-sacompay.yml:1–8`, `pom.xml:80–84` | JAR chính là source tích hợp, chưa tự đủ các bean nghiệp vụ để chạy độc lập. Default `local` nằm ở main nhưng YAML local/H2 chỉ có trong test classpath. Giữ tiện ích local đã yêu cầu, còn deployment SacomPay phải chọn rõ profile `sacompay`, root migration mới và các bean lib thật. Xác nhận transaction upstream lưu/trả được liên kết `draftId/executedVersion`, customer và dữ liệu giao dịch để đối chiếu; không tự điền chúng từ callback Mobile rồi coi là đã xác minh. |
| R03 | P1 | `ChatRequestBodyAdvice.java:54`; giới hạn ảnh tại `MessageValidator.java:64–70,74–87` | Đọc toàn bộ HTTP body vào RAM trước khi kiểm ảnh 2 MiB. Multipart đã tắt nên giới hạn multipart không bảo vệ JSON. Bổ sung giới hạn tổng body trước parse, bao gồm request không có Content-Length; đồng bộ giới hạn gateway. Đề xuất mặc định 4 MiB cho envelope JSON chứa ảnh 2 MiB base64. Không thay giới hạn ảnh giải mã hoặc định dạng request. |
| R04 | P1 | `TransactionResultRepository.java:80–118` | Mỗi result mới tải/parse snapshot theo từng trang 100 tin, kể cả khi version thực thi chính là phiếu hiện tại vừa đọc. Phiên dài hoặc version không tồn tại gây nhiều query/CLOB read. Thêm đường đọc thẳng current draft khi đúng version và PENDING_CONFIRM; giữ tra snapshot cho version cũ để callback không dùng nhầm dữ liệu đã sửa. Nếu đường version cũ vượt ngân sách trên Oracle thì tách một thay đổi tiếp theo thêm metadata draft/version có index trên message; không thêm bảng version mới ngay. |
| R05 | P1 | `oracle/0002-constraints.xml:10–16` | Hai FK chưa có index đủ cột: session.current_draft_id và turn.(chat_id,user_message_id). Thêm hai index bằng changeset mới. Lợi ích chính là kiểm FK và thao tác xóa/đổi khóa cha trong bảo trì, không phải mọi lần cập nhật số tiền/status; chi tiết ở dưới. |
| R06 | P1 | AI connect/read timeout trong `AiHttpClient.java:48–50`; turn deadline trong `ChatTurnRepository.java:88–125,215–225`; `ChatService.java:109–117`; `ApiExceptionHandler.java:63–70` | Chưa có phép đo tổng AI + banking + chờ DB. Đủ 17s read + connect + nhiều lookup có thể vượt deadline 25s và finish bị fencing từ chối dù upstream đã xong. Các lỗi được gom thành thông báo AI hoặc 503 với ít thông tin vận hành. Cần đo từng chặng, cấu hình timeout/pool/lock theo chuẩn common và kiểm trên Oracle; giữ fencing. Retry tiếp quản hiện cần cùng ID/payload sau deadline; ID mới vẫn bị PENDING chặn, cần ghi rõ trong runbook, không tự đổi policy bằng reaper. |
| R07 | P1 khi bật tính năng | `ClientConfiguration.java:22–30`, `ImageStorageService.java:25–33`, `LocalImageStorageClient.java:15–43`; `TwoLevelCacheService.java:154–168` | Storage local không tự chia sẻ giữa các instance và chưa có retention; timeout future không bảo đảm dừng I/O, có thể còn file mồ côi. Cache evict chỉ xóa L1 instance hiện tại và L2, các L1 khác còn đến TTL. Hai tính năng đang tắt, chưa dùng cache trên nghiệp vụ; giữ tắt nếu chưa có storage dùng chung/chính sách nhất quán. Khi bật cần kiểm giới hạn concurrency/timeout/retention và namespace cache riêng môi trường. |
| R08 | P1 bộ kiểm tra; P2 tinh gọn | `scripts/runtime-config.test.mjs:5–20,23–34`; `RuntimeProfileConfigurationTest.java:11–28`; `ChatTurnRepository.java:371`, hai `*Processor.edit`; `docs/service-build.md`, `docs/feature-architecture.md` | Node vẫn cấm Redis dependency dù cache đã được duyệt và vẫn yêu cầu default sacompay, trái Java test/YAML default local. Sửa test theo ranh giới đúng: Redis được dùng cho cache, không dùng để khóa lượt. Validation changes lặp ở startEdit và processor; có thể bỏ lần lặp sau cùng sau khi bảo vệ API bằng test. Docs còn tên module/controller/parser/JWT đã bỏ; cần đồng bộ trước bàn giao. |
| R09 | P1 vận hành | `AiHttpClient.java:98–101`, RequestContext có traceId nhưng các log lỗi chưa đồng bộ trace/turn | DEBUG in toàn bộ response AI, gồm nội dung và thông tin được trích xuất. Production nên ghi requestId/turnId/intent/relation/changeType/thời gian/mã lỗi, không dump payload. Dùng logging/tracing của common, phân biệt lỗi upstream với lỗi code; không đổi text/mã lỗi Mobile chỉ để cải thiện log. |

## Đối chiếu query và index

Nguồn DDL đích là `db/liquibase/changelog/oracle/liquibase-changelog.xml`. Bảng dưới đánh giá cấu trúc phù hợp với predicate/order trong source, **chưa phải execution plan đo trên Oracle**.

| Query/đường truy cập | Index hiện có | Kết luận |
|---|---|---|
| Session theo chatId, kể cả SELECT FOR UPDATE và ownership check | `pk_chat_session(chat_id)` | Giữ. Không thêm customer_id chỉ cho endpoint hiện tại; chưa có query liệt kê session theo customer. |
| Draft theo draftId + chatId; UPDATE theo draftId + chatId + expected version | `pk_transfer_draft(draft_id)` | Giữ. draftId đã duy nhất; không cần thêm index chứa version chỉ cho CAS của một dòng. |
| Completion/takeover theo turnId + attempt/state/deadline/base | `pk_chat_turn(turn_id)` | Giữ. Không tạo index khổng lồ cho toàn bộ điều kiện fencing. |
| Message theo chatId/messageId; kiểm cursor có đúng dòng/timestamp | `pk_chat_message(chat_id,message_id)` | Giữ. createdAt chỉ cần kiểm trên dòng tìm bằng khóa duy nhất. |
| Lịch sử/AI history: chatId + keyset, ORDER BY createdAt DESC,messageId DESC; max(createdAt) theo chat | `ix_chat_message_timeline(chat_id,created_at,message_id)` | Đúng thứ tự cột. Không tạo thêm bản DESC trùng bộ cột; kiểm descending scan/stopkey và buffer reads trên Oracle. |
| Replay và chống trùng client/request ID | `uq_turn_client(chat_id,client_message_id)` | Giữ unique constraint. Không tạo thêm index thường cùng cột. |
| Transaction đã được liên kết | `uq_turn_transaction(transaction_key)` | Giữ unique constraint. Không đưa customerId vào key để cho phép cùng giao dịch gắn sang phiên khác. |
| Có PENDING trong phiên; failPending khi đóng phiên | `ix_turn_pending(chat_id,state,deadline)` | Hai cột đầu phù hợp. Deadline hiện không dùng cho job quét toàn hệ thống; không thêm index deadline riêng. Nhánh check theo baseDraftId chỉ lọc trong PENDING của phiên, không cần index nữa khi mỗi phiên chỉ có một lượt PENDING hợp lệ. |
| FK draft → session và bảo trì theo chat | `ix_draft_chat(chat_id)` | Giữ trên baseline mới; kiểm inventory riêng nếu DB chạy đường migration legacy. |
| Tìm snapshot draft/version nằm trong CLOB tin nhắn | Không có predicate SQL trên draft/version | Timeline chỉ giúp từng trang; không biến vòng lặp parse JSON thành lookup trực tiếp. Xử lý bằng R04 trước. |

Oracle có thể đọc B-tree theo chiều giảm để đáp ứng ORDER BY DESC; vì vậy không cần một index DESC thứ hai chỉ vì query trả tin mới nhất trước. [Oracle Optimizer Access Paths](https://docs.oracle.com/en/database/oracle/oracle-database/19/tgsql/optimizer-access-paths.html).

### Hai index nên bổ sung

DDL dưới đây chỉ là đề xuất, chưa chạy:

```sql
CREATE INDEX ix_session_current_draft ON chat_session(current_draft_id);
CREATE INDEX ix_turn_user_message ON chat_turn(chat_id,user_message_id);
```

| FK | Index đầy đủ hiện tại |
|---|---|
| chat_message.chat_id → chat_session.chat_id | PK message đã có chat_id ở đầu |
| transfer_draft.chat_id → chat_session.chat_id | ix_draft_chat trên baseline mới |
| chat_turn.chat_id → chat_session.chat_id | uq_turn_client/ix_turn_pending có chat_id ở đầu |
| chat_session.current_draft_id → transfer_draft.draft_id | Thiếu |
| chat_turn.(chat_id,user_message_id) → chat_message.(chat_id,message_id) | Thiếu; index có chat_id rồi client_message_id/state không bao phủ đủ FK này |

Hai index bổ sung giúp tránh quét/khóa child table khi bảo trì xóa hoặc sửa khóa cha. Luồng hiện tại không xóa cha, nên không quy lỗi latency gửi tin hiện tại cho hai index còn thiếu. Oracle mô tả ngoại lệ khi khóa cha không bao giờ được sửa/xóa; production cần tính cả vòng đời retention. [Oracle Locks and Foreign Keys](https://docs.oracle.com/en/database/oracle/oracle-database/19/cncpt/data-concurrency-and-consistency.html).

Thêm file changeset mới và include sau migration 008 ở cả hai root nếu còn hỗ trợ DB local cũ. Không sửa changeset baseline đã phát hành, không tự drop index/constraint, không chuyển root migration trên DB đã có dữ liệu. Baseline mới và legacy không có inventory FK/index hoàn toàn giống nhau; không suy từ tên entity rằng DB đã có index.

### Kiểm chứng cần làm trên Oracle UAT

1. DBA xuất USER_INDEXES/USER_IND_COLUMNS, USER_CONSTRAINTS/USER_CONS_COLUMNS, USER_OBJECTS/USER_ERRORS cho bốn bảng; kiểm status/validation và trigger TR_TURN_REPLAY.
2. Lấy SQL thực do Hibernate sinh cho trang đầu, trang sâu, max timestamp, retry/PENDING, CAS và result. Giữ bind, kiểu dữ liệu và ORDER BY thực; không chỉ EXPLAIN một SQL tự viết khác app.
3. Tạo dữ liệu tổng hợp trên schema kiểm thử riêng: nhiều session, một session dài, timestamp trùng, nhiều COMPLETE và tối đa một PENDING/session; kiểm limit 2/20/100, cursor sâu và version callback cũ/không tồn tại.
4. DBA thu runtime plan/statistics của SQL đã chạy bằng `DBMS_XPLAN.DISPLAY_CURSOR(sql_id, child_number, 'ALLSTATS LAST +PREDICATE')`. Cần bật thu statistics cho phiên kiểm thử và có quyền đọc các view tương ứng; không cấp quyền catalog rộng cho user ứng dụng. [Oracle DBMS_XPLAN](https://docs.oracle.com/en/database/oracle/oracle-database/19/arpls/DBMS_XPLAN.html).
5. Đối chiếu access/filter predicates, actual rows, buffer gets, số dòng/CLOB đọc, sort/temp và thời gian chờ khóa. Với history có chọn lọc trên dữ liệu lớn, kiểm việc seek theo cursor và dừng ở limit+1; full scan bảng nhỏ không tự động là lỗi.
6. Chạy cạnh tranh hai instance: cùng ID/cùng payload, ID khác khi PENDING, takeover sau deadline, worker cũ, sửa draft lúc lookup result, callback lặp/callback sau đóng phiên. Kết quả vẫn chỉ một lượt/receipt, không ghi đè phiếu khác.

Số tải mục tiêu, P95 và dung lượng lịch sử production chưa được cung cấp. Chưa thể cam kết SLA hay chốt thêm index theo chọn lọc/cardinality khi chưa có số đo đó.

## Giữ nguyên trong đợt refactor

- JSON Mobile camelCase, enum/role/missingFields, header ngôn ngữ, UUID USER và tất cả endpoint.
- Typed DTO upstream; không thêm lại evidence/schema validation AI đã bỏ theo yêu cầu.
- Kiểm quyền, payload hash, replay, unique constraints, session lock và điều kiện CAS/fencing. `@Version` không thay thế tự động điều kiện của bulk JPQL hiện tại.
- Snapshot lịch sử và receipt thật qua TransactionResultClient; không giả lập thành công để vượt gate tích hợp.
- Cache chưa áp dụng nghiệp vụ, ảnh vẫn đi AI, storage chỉ chạy cho IMAGE khi bật.
- React/banking mock và H2 để kiểm thử; không đưa vào artifact triển khai. Giữ migration lịch sử dù package cũ trông như code dư.

Kế hoạch thực thi: [Go-live hardening](../superpowers/plans/2026-12-09-go-live-hardening.md).
