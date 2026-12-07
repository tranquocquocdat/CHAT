# Typed-only ChatMapper implementation

## Authorization and scope

The user confirmed that the service has not gone live and there is no data requiring
legacy compatibility. Remove legacy runtime readers, keeping Mobile/AI contracts,
database schema, migrations and retry semantics intact. Do not reset any local DB.

## Implementation

- [x] Add a regression rejecting a retired replay shape; observe the old reader accept it (RED).
- [x] Replace JSON-tree traversal with direct ChatMessage/SendResponse deserialization.
- [x] Keep typed snapshot defaults and amount suggestion normalization in one place.
- [x] Use TaskDraftEntity.taskType to select the concrete draft class; remove JSON header aliases.
- [x] Remove mapper repository dependencies and the redundant topup JSON discriminator.
- [x] Replace obsolete legacy runtime tests with current-format mapping/history/replay tests.
- [x] Leave migration code and migration compatibility tests unchanged.
- [x] Update source documentation and AGENTS.md to supersede legacy runtime instructions.
- [x] Run full clean verification with an isolated build directory and inspect API/schema diffs.

Historical migration fixtures still deliberately use their old representation. Domain
state property annotations remain unchanged except removal of redundant _task_type.
Only the current-format application is supported; old local messages/replays are no
longer projected or normalized into the new format.

Verification: isolated clean Maven verify BUILD SUCCESS, 302 tests, zero failures/errors/skips; layout 5/5; format and diff --check passed. Log: `.local/typed-only-final.log`. Runtime compatibility tests were replaced, not migration tests. Main mapper has no JsonNode/ObjectNode or repository dependency. No DB or upstream deployment was modified.
