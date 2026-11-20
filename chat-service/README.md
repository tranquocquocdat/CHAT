# Chat Service demo

Java 21 / Spring Boot 3.5.7. The root README contains the complete stack commands and API examples. All fixture accounts, users, tokens and keys are fictitious.

From this directory, PowerShell:

```powershell
$env:JAVA_HOME='C:/Program Files/Microsoft/jdk-21.0.11.10-hotspot'
$env:Path="$env:JAVA_HOME/bin;$env:Path"
mvn '-Dmaven.repo.local=E:/IT-project/sami/.cache/m2' verify
java -jar target/chat-service-0.1.0.jar --spring.profiles.active=local --debug=false
```

Start the independent HTTP AI mock on port 8091 first. `local` uses a persistent H2 database and process-local expiring leases. `demo` uses Spring Data JPA/Hibernate over the Oracle driver, Liquibase Oracle migrations and Redis SET NX PX leases with owner-checked Lua release. The application requires one of these explicit profiles and has no production authentication adapter. Liquibase owns DDL; Hibernate validates the existing schema with Open EntityManager in View disabled. See [migration/adoption](../docs/database-liquibase.md) for existing databases; Oracle legacy adoption is opt-in.

Configuration: `ORACLE_URL`, `ORACLE_USER`, `ORACLE_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, `AI_BASE_URL`, `AI_INTERNAL_KEY`, `AI_TIMEOUT_MS` (17000), `TURN_TIMEOUT_MS` (25000), `IMAGE_LIMIT_BYTES` (2097152), `IMAGE_TEMP_DIR`, `IMAGE_ENCRYPTION_KEY` (base64 AES key), `CHAT_PORT` (8080). Default credentials and encryption key are demo fixtures. PNG/JPEG dimensions are capped at 4096 per side and 16 million pixels; decoded byte size is checked before a turn is stored.

Spring AI 1.1.5 Generic Model adapts the existing /understand HTTP business contract through a configured UnderstandModel bean and typed request/result DTOs. It does not require an OpenAI-compatible service or provider key. No automatic transport retry or Spring AI memory is used; Oracle owns business state/replay. EDIT_DRAFT applies typed form changes locally and rechecks fixture policies. See the root README for CHAT/NEED_EDIT, active_draft markers, fake balances/limits/risk, availability and image attempt settings. Liquibase change002 adds/adopts the persisted consecutive image failure counter.

Swagger UI is at `/swagger-ui/index.html`; OpenAPI JSON/YAML at `/v3/api-docs` and `/v3/api-docs.yaml`. The canonical contract is copied from contracts into the executable JAR. [Integration guide](../docs/chat-service-integration.md) includes authorization, requests, response rendering, retry and history examples.

## Persistence and retry

The session row is the database serialization point. One short transaction records the user message and a PENDING turn. HTTP AI and fixture lookup happen after that commit. A second short transaction verifies ACTIVE session, current attempt token, deadline and both base draft ID/version, then records the assistant message, current draft and complete response for replay. Session stores only current_draft_id; transfer_draft keeps one mutable row per draft. History snapshots remain in chat_message. Redis never replaces database fencing. Closing a session marks its pending turns FAILED; retries of a failed turn cannot restart it.

Completed retries with the same `(chat_id, client_msg_id)` and immutable payload replay the saved response with the same IDs. A different payload returns `IDEMPOTENCY_CONFLICT`. Object key order does not change the payload hash. During processing, retries and additional messages return `TURN_IN_PROGRESS`. After a worker crashes or its deadline expires, retry **the original ID and payload**: that request atomically claims a new attempt and reuses the existing user message. Other IDs remain blocked until this original turn is recovered. Only the current unexpired attempt can complete. A closed session rejects all continuation and history, and fences in-flight completion.

Draft version numbers increase within each draft, starting at1 for each new draft ID; message/replay snapshots are immutable. A new QR after a reviewable draft starts a fresh draft and cannot inherit its old amount. Options are opaque random references tied to the stored session, draft and version. Actual transfer confirmation is outside the demo.

History uses `(chat_id, sequence)` keyset pagination with a matching index. A cursor encodes its chat and oldest returned sequence; invalid, nonexistent or foreign cursors return 400. Timestamps are display metadata and never decide pagination order.

## AI and images

The HTTP request follows `../contracts/ai-service.openapi.json` and `../docs/source-audit.md`. It sends only the current message/image and minimal task state; it omits owner, tokens, contacts, source account and destination values from stored drafts. Text/image candidates require literal current-source evidence; Chat independently normalizes money, banks and account numbers. The official recipient name comes only from the fixture lookup. Differing verified values leave the field undetermined.

ZXing decodes real images; VietQR parsing validates TLV lengths/duplicates, CRC16, AID, transfer service, currency, country, bank, account and amount. Valid QR fields remain usable after AI failure. A QR/text amount conflict leaves amount unset and the draft nonreviewable. The current demo does not perform general-purpose OCR; the fixture mock marks unrelated images as non-documents.

Only AES-GCM ciphertext reaches temporary image files. The decoder uses memory streams, images are deleted in `finally`, and startup reclaims encrypted images older than 24 hours in unlocked stale instance directories. Per-instance OS locks prevent cleanup from touching another live instance. History stores attachment media type only, and cannot retrieve image bytes.

## Verification

`mvn verify` exercises JPA/Hibernate/H2 and a real in-process HTTP AI server, not Oracle or Redis. Tests cover multi-turn same-draft filling, evidence validation, idempotency and immutable payload conflict, stable cursor pagination, ownership, beneficiary ambiguity, stale actions, concurrent/closed-session fencing, expired-attempt takeover, real QR fixtures/fallback/conflict, and encrypted-image cleanup. Persistence integration tests cover large Unicode CLOBs, whole-transaction rollback, database row-lock serialization, attempt fencing and duplicate-ID history protection. Oracle and Redis integration must be exercised with the root Compose stack when Docker is available. No Oracle/Redis runtime verification is claimed by the local tests.
