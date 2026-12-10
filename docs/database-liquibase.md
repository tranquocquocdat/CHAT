# Migration bằng Liquibase

> Handoff Oracle mới ngày 08/12/2026: dùng [baseline SacomPay](oracle-migration-handoff.md). Profile sacompay hiện tạo thẳng bốn bảng qua root oracle/liquibase-changelog.xml. Các mô tả migration chuyển đổi và phiên bản dependency bên dưới là lịch sử cho đường legacy/local, không phải hướng dẫn triển khai schema SacomPay mới.

## Cập nhật happy case 26/11/2026

Runtime giữ bốn bảng JPA: chat_session (phiên/current_draft_id), chat_message
(snapshot tin), chat_turn (idempotency/attempt/replay), transfer_draft (phiếu hiện
tại, gồm chuyển tiền và nạp điện thoại). Snapshot mới dùng text/draft typed;
StoredChatJson đọc tương thích blocks/replay cũ, không ghi lại dữ liệu khi đọc.
Cột image_failures của migration cũ không còn mapped hoặc được dùng bởi runtime;
giữ vật lý và giữ changelog đã áp dụng. Không thêm bảng/khóa phân tán cho lần này.

## Chuẩn hiện tại

Migration runtime dùng Liquibase4.31.1 theo Spring Boot3.5.7 BOM. JPA/Hibernate chỉ validate schema, open-in-view=false; không dùng ddl-auto update/create. Dependency và cấu hình Flyway đã gỡ. SQL V1/V2 trong db/migration được giữ nguyên làm payload legacy để tránh thay đổi schema, nhưng được Liquibase điều khiển hoàn toàn.

Nguồn chính: [db.changelog-master.xml](../sacompay-chat-service/src/main/resources/db/liquibase/changelog/0001-initialize-schema.xml). logicalFilePath cố định là db/changelog/db.changelog-master.xml; không đổi ID/author/path hoặc sửa SQL của changeset đã chạy. Thay đổi DB tiếp theo phải thêm changeset mới.

| Changeset | DB | Payload / việc làm |
| --- | --- | --- |
|001-create-chat-h2 |h2 | V1 tạo4 bảng, FK, unique và index |
|002-image-attempts-h2 |h2 | V2 thêm image_failures mặc định0 |
|001-create-chat-oracle |oracle | V1 Oracle cùng mô hình, dùng VARCHAR2/NUMBER/CLOB |
|002-image-attempts-oracle |oracle | V2 Oracle thêm image_failures |
|003-minimal-draft-schema |h2, oracle | Preflight dữ liệu, chuyển phiếu hiện tại và bỏ schema version legacy |

V1/V2 là baseline legacy bất biến. Changeset `003-minimal-draft-schema` chạy tiếp trên H2 và Oracle để chuyển sang schema tối giản; không sửa checksum/SQL baseline.

## V3: schema phiếu tối giản

Changeset `003-minimal-draft-schema` chuyển trạng thái hiện tại của mỗi phiếu sang `transfer_draft(draft_id, chat_id, version, body_json)`. Phiên chỉ giữ `current_draft_id`; lượt giữ thêm `base_draft_id` cùng `base_version` để chặn worker cũ khi hai phiếu khác nhau có cùng version. `PROCESSING` legacy được chuẩn hóa thành `PENDING`. Runtime dùng `PENDING`, `COMPLETE`, `FAILED`; đóng phiên chuyển các lượt còn chờ sang `FAILED`.

Quy tắc `COMPLETE` phải có `replay_json` được bảo vệ bằng CHECK `ck_turn_replay` trên H2. Oracle không cho CHECK tham chiếu CLOB, nên dùng trigger `tr_turn_replay` trước INSERT/UPDATE; vi phạm trả `ORA-20001`. User migration Oracle cần thêm quyền `CREATE TRIGGER`. Trigger được gửi nguyên khối PL/SQL qua JDBC, không có dấu `/` của SQL*Plus. Xem [giới hạn constraint của Oracle](https://docs.oracle.com/en/database/oracle/oracle-database/21/sqlrf/constraint.html).

Preflight Java chạy trước DDL V3, đối chiếu latest/session/base identity và kiểm snapshot lịch sử. Mỗi version cũ không còn là latest phải còn snapshot công khai tương đương trong `chat_message.body_json` hoặc `chat_turn.replay_json`; các field nội bộ bắt đầu bằng `_` và `bank_options` được bỏ qua khi so sánh. Latest giữ nguyên full body trong `transfer_draft`. Message và replay CLOB đã có không bị viết lại.

Sau preflight và copy, V3 bỏ `transfer_draft_version`, `chat_session.draft_json` và `chat_session.draft_version`. Schema runtime có đúng bốn bảng nghiệp vụ; không giữ bảng archive trong cùng schema.

Nếu thiếu snapshot hoặc identity không nhất quán, migration HALT trước DDL. Cần backup, đối chiếu và lưu trữ/khôi phục snapshot có chủ đích trước khi chạy lại; không bỏ qua preflight hoặc xóa dữ liệu để vượt lỗi. Oracle DDL có implicit commit: dừng writer, backup trước nâng cấp, và dùng backup/quy trình DBA để phục hồi nếu DDL bất ngờ lỗi giữa chừng.

## Tạo database mới

Chạy ứng dụng với profile local hoặc demo. Liquibase chạy trước JPA, lấy lock DATABASECHANGELOGLOCK, áp dụng hai changeset baseline theo DBMS và `003-minimal-draft-schema`, rồi ghi DATABASECHANGELOG. Hibernate kiểm schema sau đó; API chỉ sẵn sàng khi khởi động thành công.

```powershell
# Local H2, HTTP AI mock, dữ liệu fixture:
powershell -ExecutionPolicy Bypass -File scripts/start-local.ps1
```

Profile demo đọc ORACLE_URL/ORACLE_USER/ORACLE_PASSWORD và REDIS_HOST/REDIS_PORT như compose.yaml. User Oracle phải có quyền tạo/đổi các object cần thiết trong schema của mình. Không đưa credential thật vào source hoặc command đã ghi log.

## Tiếp nhận database cũ từ Flyway

Giữ nguyên flyway_schema_history; Liquibase không chuyển/xóa bảng đó. Nhánh adoption chỉ đánh dấu changeset tạo bảng là MARK_RAN sau khi nhận ra schema legacy phù hợp; nếu thiếu image_failures thì chỉ chạy V2. Lần khởi động sau được quản lý bởi DATABASECHANGELOG, không cần bật adoption tiếp.

Điều kiện bảo vệ gồm: đủ4 bảng, các column V1, PK, unique chống trùng message/turn, index lịch sử/lượt; có marker Flyway khi nhận legacy và đã opt-in. Schema thiếu/không nhận ra bị HALT, không tạo bù tùy tiện. Guard không thay thế việc DBA đối chiếu kiểu dữ liệu, FK và lịch sử/checksum legacy; Hibernate còn validate kiểu/column khi ứng dụng mở.

| Profile | LIQUIBASE_ADOPT_LEGACY mặc định |
| --- | --- |
|local |true, để nâng cấp file demo đã có |
|demo/Oracle |false, cần chủ DB bật rõ ràng sau kiểm tra/backup |

Quy trình Oracle đang có dữ liệu:

1. Dừng/kiểm soát các instance ghi dữ liệu theo quy trình triển khai của đội DB.
2. Backup DB/schema và đối chiếu V1/V2 legacy với schema thật.
3. Xác nhận đây là schema ChatPay cần tiếp nhận, không phải schema chỉ tình cờ có tên bảng giống.
4. Cấu hình LIQUIBASE_ADOPT_LEGACY=true trong môi trường deployment cho lần tiếp nhận.
5. Khởi động một instance, kiểm log Liquibase, DATABASECHANGELOG, Hibernate validate và API health/readiness.
6. Tắt flag adoption sau khi đã tiếp nhận, rồi mở các instance còn lại.

Đối với local, script stop-local chỉ dừng các PID đã xác minh thuộc workspace. Backup file .local/chat.mv.db sau khi process Java đã dừng; không copy file đang mở để coi là backup nhất quán. Không xóa .local/chat.mv.db để "sửa" lỗi migration.

## Kiểm tra sau migration

```sql
SELECT ID, AUTHOR, FILENAME, EXECTYPE, ORDEREXECUTED
FROM DATABASECHANGELOG
ORDER BY ORDEREXECUTED;

SELECT COUNT(*) FROM chat_session;
SELECT COUNT(*) FROM chat_message;
SELECT COUNT(*) FROM chat_turn;
SELECT COUNT(*) FROM transfer_draft;
```

Fresh DB có 4 dòng EXECUTED. Legacy V2 tiếp nhận có 2 dòng MARK_RAN, V3 và V4 EXECUTED; legacy V1 có 1 MARK_RAN, V2–V4 EXECUTED. Khởi động lại không thêm dòng hoặc chạy lại DDL. So sánh số hàng/nội dung nghiệp vụ trước/sau; chạy luồng hai lượt, replay và lịch sử.

## H2 tương thích tên chữ thường

Local giữ DATABASE_TO_LOWER=TRUE để mở được file demo cũ. Liquibase4.31 mặc định chuẩn hóa tên H2 thành chữ hoa, gây lỗi tìm bảng/nhận schema khi chạy lại. LowercaseH2Database được đăng ký qua ServiceLoader cho H2 và chỉ đổi cách chuẩn hóa khi JDBC metadata báo storesLowerCaseIdentifiers=true; H2 tên chữ hoa vẫn chạy logic gốc của H2Database. Oracle giữ implementation chuẩn của Liquibase. Local cấu hình schema public và tracking table chữ thường tương ứng.

## Khôi phục và phát triển tiếp

Guard nhận diện cả baseline legacy trước V3 và schema tối giản sau V3. Không thay đổi baseline V1/V2; mọi thay đổi schema tiếp theo phải có changeset riêng và cập nhật guard tương ứng khi đổi/xóa đối tượng được kiểm tra.

Không có rollback phá hủy dữ liệu cho baseline. SQL-file changeset không cung cấp rollback tự động. Khi cần phục hồi, dùng backup/quy trình DBA hoặc migration sửa tiến; không dùng dropAll, clearCheckSums, changelogSync hay sửa lịch sử để vượt một lỗi chưa hiểu.

Nếu precondition HALT: xem bảng/cột/constraint nào thiếu, kiểm profile, schema, marker legacy và flag adoption. Nếu checksum sai: kiểm xem SQL/changelog đã chạy có bị sửa không. Nếu lock còn giữ: xác minh process migration cũ thực sự đã kết thúc trước khi đội DB giải phóng lock. Lock migration của Liquibase độc lập với Redis lease theo chatId.

Test tự động gồm fresh schema, repeat startup, tiếp nhận V1/V2 bảo toàn dữ liệu, từ chối partial/unrecognized schema và thiếu uniqueness. H2 test không chứng minh Liquibase/JPA CLOB/locking trên Oracle; live Oracle/Redis và Docker phải ghi nhận riêng trong [verification.md](verification.md).

## V4: loại phiếu

Changeset `004-draft-task-type` thêm `transfer_draft.task_type` (VARCHAR32, NOT NULL, default `transfer.domestic`). Check constraint nhận thêm `mobile.topup`. Body, replay và lịch sử cũ giữ nguyên. Entity `TaskDraftEntity` vẫn map bảng vật lý `transfer_draft`. Xem [nạp điện thoại](mobile-topup.md).

## V6: định danh tin trong phiên

Changeset `006-scoped-message-identity` giữ nguyên dữ liệu và JSON, thay PK
chat_message bằng `(chat_id,message_id)` và FK lượt bằng `(chat_id,user_message_id)`.
USER mới dùng UUID client làm message_id; lượt cũ giữ liên kết vật lý cũ. Không thêm
bảng/cột. Có kiểm tra tham chiếu sai phiên trước DDL. Thử migration và restart trên
bản sao DB trước khi nâng; Oracle DDL có implicit commit. Xem [quy tắc ID](user-message-id.md).
## Sửa phiếu và kết quả giao dịch

Changeset `007-draft-lifecycle` giữ nguyên bốn bảng và JSON cũ. `chat_turn.operation`
mặc định MESSAGE; EDIT_DRAFT và UPDATE_RESULT không có user_message_id. CHECK
`ck_turn_operation` chỉ cho phép MESSAGE có USER và hai thao tác typed không USER.
`transaction_key` có unique constraint, chứa taskType + transactionId cho kết quả cuối.
Snapshot phiên bản đã xác nhận được tra trong tin SAMI lịch sử, không thêm bảng version.
Kết quả lưu nguyên tử: trạng thái cuối của phiếu, một tin SAMI có transaction và replay.
Không giữ transaction DB khi gọi AI hoặc banking. API result nhận kết quả cuối từ Mobile, không tra cứu Transaction Service; không cần thay đổi schema cho status/completedAt của request.

## Định danh khách hàng

`ChatSessionEntity.customerId` lấy từ ContextUtils do SacomPay common cung cấp, map vào `chat_session.customer_id`.
Migration `008-session-customer` đổi tên cột `owner_id` thành `customer_id`, giữ nguyên dữ liệu,
và thêm `user_name VARCHAR(64)` cho SĐT đăng nhập lấy qua ContextUtils.userName(). Session cũ hoặc common chưa có userName
để null; request mở phiên không cần body. Không lưu access token.

Changeset cũ giữ nguyên checksum; preflight của root legacy chấp nhận tên cột mới để restart.
Cả root Oracle mới và root nâng cấp đều include `0002-session-customer.xml`.
