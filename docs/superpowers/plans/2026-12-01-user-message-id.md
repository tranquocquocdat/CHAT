# One public ID for USER messages

Approved scope: request keeps clientMessageId (canonical UUID required); USER
messageId equals that UUID; response removes clientMessageId. SAMI IDs remain server
generated. New stored USER rows use the same UUID. Existing rows and replay JSON
remain unchanged; StoredChatJson normalizes their public IDs on read.

DB uses composite (chat_id,message_id) primary key so UUID reuse in another session
is independent. A new Liquibase change replaces the old message FK with a scoped
FK. Keep chat_turn.user_message_id as the physical row link for legacy rows; it is
not another public identifier. No edits to applied changesets and no JSON rewrite.
History cursors use physical row identity while response IDs may be normalized.

Implementation on main, retaining all existing changes:

- [x] Tests: UUID validation, public serialization, retry/history equality,
  cross-session reuse, old stored JSON and schema upgrade preservation.
- [x] Composite JPA identity and Liquibase migration; scoped queries and cursor.
- [x] Remove response field, enforce UUID requests, adapt legacy reads.
- [x] FE merge/pending/retry uses only messageId; retain remote-wire adapter.
- [x] OpenAPI generation, Postman assertions, docs and Mobile page.
- [x] Isolated Java/FE build and tests; browser/API checks; back up local DB
  before applying migration to script-owned runtime. Do not stop IntelliJ.
