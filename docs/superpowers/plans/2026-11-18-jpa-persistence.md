# Spring Data JPA persistence migration

> Tài liệu lịch sử của đợt triển khai. Không dùng các field/schema cũ bên dưới
> làm contract hiện hành; xem [team-contract](../../team-contract.md).

**Goal:** Adopt the user's project standard of JPA entities and Spring Data repositories while preserving ChatPay behavior and the existing Flyway schema.

**Approach:** Keep ChatRepository as the persistence facade called by the application. Map chat_session, chat_message, chat_turn and transfer_draft_version with explicit column names and CLOB mappings. Use Spring Data for inserts/lookups/keyset paging and JPQL conditional updates for attempt ownership/version fencing. Keep TransactionTemplate backed by JpaTransactionManager, with separate start/finish transactions and no transaction over remote AI. Disable Open EntityManager in View and let Flyway own DDL, using Hibernate validation only. Retain the explicit business draft_version rather than introducing a new ORM version column.

**Workspace:** Work in the current checkout as in the authorized previous tasks, preserving the user's IDE state. An unrelated untracked sacompay-chat-service/.idea/vcs.xml is left untouched and excluded as IDE metadata.

- [x] Add a regression for rollback/CLOB/fencing behavior and observe the JPA availability gap.
- [x] Add starter-data-jpa, four entities (composite draft-version key) and four Spring Data repositories.
- [x] Replace all production JdbcTemplate usage with JPA repository operations, retaining SQL-independent validation and wire behavior.
- [x] Run clean verify, schema validation, packaged mock/remote flow checks, and independent review.
- [x] Update documentation, record actual limitations and verification, and commit the completed migration.

**Validation:** Existing72 tests pin API ownership, replay, takeover, late completion, history and QR behavior. Add persistence integration coverage for large Unicode CLOB values, rollback on conflicting sequence and real database row-lock serialization. Test H2 in Oracle compatibility mode; live Oracle/Redis remain an infrastructure-dependent check. Do not alter migrations or fixture/contract content.

## Execution record

- Initial JPA test compile failed because entities/repositories did not exist. After implementation, targeted persistence/API suite21 passed.
- A new duplicate-ID history test failed because default Spring Data save merged a new object with an assigned existing ID. Added the standard Persistable lifecycle flag for assigned IDs; the history test and full suite then passed.
- Clean verify:76 tests,0 failures/errors/skips;51 Java files format-compliant. Production source has no JdbcTemplate/native SQL. Flyway migrations, contracts, fixtures and frontend are unchanged.
- Existing file-backed local H2 database starts with Hibernate schema validation and no new migration. Packaged legacy HTTP mock smoke passed13 groups.
- Independent read-only review found no important actionable issue. It confirmed assigned/composite IDs and attempt/version fences; current facade snapshots avoid relying on stale managed entities after JPQL bulk updates. Live Oracle validation/CLOB/locking remain unverified.
- An IDE-generated vcs.xml became staged independently while this work ran. Preserve that staged file and commit only this task's explicit paths.
- Final remote-AI smoke, objection smoke and8-case desktop/mobile browser chat smoke passed on the JPA JAR. Documentation is updated; commit only this task's paths, keeping the IDE index entry untouched.
