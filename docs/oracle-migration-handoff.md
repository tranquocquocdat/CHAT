# Migration Chat Service trên SacomPay

Schema đích đã được xác nhận mới, chưa có bảng/dữ liệu Chat. Baseline tạo trực tiếp schema hiện tại, không chạy chuỗi chuyển đổi dữ liệu cũ.

```text
src/main/resources/db/liquibase/changelog/oracle/
├── liquibase-changelog.xml
├── 0001-initialize-schema.xml
└── 0002-constraints.xml
```

Profile sacompay chọn `classpath:db/liquibase/changelog/oracle/liquibase-changelog.xml`. Có thể override bằng LIQUIBASE_CHANGELOG; không đổi sang changelog cũ sau khi đã chạy baseline mới. Mỗi schema chỉ dùng một đường migration.

| Bảng | Vai trò |
|---|---|
| chat_session | customer_id, user_name, state, current_draft_id |
| chat_message | PK (chat_id,message_id), created_at epoch milliseconds, body_json CLOB |
| chat_turn | Idempotency, attempt/deadline/base version, operation, transaction_key, replay_json |
| transfer_draft | Phiếu hiện tại cho chuyển tiền/nạp điện thoại, version/task_type/body_json |

Không tạo sequence/identity, bảng version cũ, cột seq/next_seq/image_failures/draft_json hoặc dữ liệu mẫu. ID do ứng dụng sinh. Oracle dùng VARCHAR2, NUMBER(19,0) cho long, NUMBER(10,0) cho int, CLOB cho JSON.

Unique chống trùng lượt theo (chat_id,client_message_id) và transaction_key; FK tin USER theo cùng chat; index timeline/pending/draft theo chat. Check giữ state, version, task_type, base version và operation. COMPLETE bắt buộc replay_json: Oracle dùng trigger tr_turn_replay vì CLOB không dùng được trong CHECK tương ứng. PL/SQL được gửi nguyên khối qua JDBC với splitStatements=false, không thêm dấu `/` SQL*Plus.

## Triển khai

1. DBA chuẩn bị schema owner và quota/storage theo chuẩn nội bộ. Source không tạo user, grant rộng hoặc hardcode tablespace.
2. Kết nối migration bằng schema owner đích, có quyền tạo bảng/index/constraint/trigger trong schema đó. Nếu dùng tài khoản migration khác owner, DBA phải cấu hình session/schema và quyền tương ứng trước; bộ này không tự giả định quyền liên schema.
3. Cấp ORACLE_URL, ORACLE_USER, ORACLE_PASSWORD qua secret của môi trường. Không đưa credential vào source/log.
4. Giữ Hibernate ddl-auto=validate. Liquibase chạy trước Hibernate; không dùng update/create.
5. Chạy một instance/pipeline migration trước. Kiểm DATABASECHANGELOG, DATABASECHANGELOGLOCK, bốn bảng, constraint/index. Trong USER_OBJECTS trigger TR_TURN_REPLAY phải VALID, USER_ERRORS không có lỗi.
6. Smoke test mở phiên, lưu tin, sửa phiếu, retry và result trước khi mở các instance còn lại.

Nếu pipeline DBA quản lý migration riêng, chỉ tắt Liquibase app bằng SPRING_LIQUIBASE_ENABLED=false sau khi schema đã đúng; vẫn giữ JPA validate. Khi chuyển source sang project nội bộ cần copy đủ ba file và cấu hình entrypoint, không include cả root legacy lẫn baseline mới.

## Quy tắc migration

- Lần đầu HALT nếu đã có bất kỳ bảng Chat hoặc transfer_draft_version; không adopt/MARK_RAN/drop/truncate.
- Chạy lại bỏ qua changeset đã ghi nhận, không reset dữ liệu.
- Không sửa ID/author/logicalFilePath/nội dung sau khi changeset đã chạy ở bất kỳ môi trường nào. Thay đổi tiếp theo thêm file mới.
- DDL Oracle có implicit commit. Nếu lỗi giữa chừng, dừng rollout để DBA đối chiếu object đã tạo; không tự clear checksum/changelogSync/xóa bảng. Không cung cấp rollback xóa dữ liệu tự động; rollback DDL cần quy trình DBA/backup.
- Baseline chưa chạy trên Oracle thật; H2 test/offline Oracle dialect không xác nhận quyền, version Oracle, trigger hoặc storage ở môi trường đích.

## Kiểm chứng

FreshSchemaTest kiểm tạo mới/chạy lại/guard schema có sẵn và constraint. FreshSchemaJpaTest kiểm Hibernate validate/repository trên schema không có cột legacy. OracleBaselineSqlTest sinh DDL offline Oracle 19, kiểm NUMBER/CLOB và trigger nguyên khối.

```powershell
./scripts/mvn.ps1 '-Dservice.build.directory=E:/IT-project/sami/.local/oracle-baseline-check' '-Dtest=FreshSchemaTest,FreshSchemaJpaTest,OracleBaselineSqlTest' '-Doracle.ddl.output=E:/IT-project/sami/.local/oracle-fresh-preview.sql' test
```

Preview chỉ để review, XML là nguồn chuẩn. Preview không phải script SQL*Plus chạy nguyên văn do delimiter PL/SQL; production chạy bằng Liquibase app/pipeline.

Các changelog/SQL/Java migration cũ giữ nguyên checksum và tiếp tục phục vụ DB local cũ/test nâng cấp. Không chuyển DB đã chạy baseline mới sang chuỗi cũ hoặc ngược lại. Mở rộng schema phải quản lý rõ cho các nhánh còn sử dụng, không include baseline mới lên DB cũ.

Tham khảo: [Liquibase sql](https://docs.liquibase.com/change-types/sql.html), [Oracle constraints](https://docs.oracle.com/en/database/oracle/oracle-database/19/sqlrf/constraint.html).

## Định danh session

Root include thêm `../0002-session-customer.xml`: changeset `008-session-customer`
rename `owner_id` thành `customer_id` và thêm `user_name VARCHAR(64)`.
CustomerId cũ giữ nguyên; user_name của session cũ là null. UserName của session mới
là SĐT đăng nhập lấy qua ContextUtils từ SacomPay common, cùng với customerId.
Các changeset baseline đã phát hành không bị sửa; root legacy chỉ mở rộng preflight
cho tên cột mới để restart, không đổi checksum changeset cũ.
