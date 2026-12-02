# Chat Service demo

Java 21 / Spring Boot 3.5.7. The demo prepares reviewable transfer and mobile-topup
drafts through text, images and form edits. It does not execute payments or MFA.
Use the [root README](../README.md) for complete stack commands and curl examples.

From the repository root in PowerShell:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 verify
```

Run the packaged application after supplying the configured AI credentials:

```powershell
java -jar sacompay-chat-service/target/sacompay-chat-service-0.1.0.jar
```

`local` is the default profile and uses persistent H2 in Oracle mode. `demo` uses
Oracle through ORACLE_URL/ORACLE_USER/ORACLE_PASSWORD. Both use Spring Data JPA,
Liquibase migrations and Hibernate schema validation with Open EntityManager in
View disabled. Session-row locking and chat_turn attempts coordinate work; no
Redis or process-local lease is required. Demo bearer authentication is available
only in these profiles and does not provide production identity integration.

## Current contracts and source

- [Typed chat flow](../docs/typed-chat-flow.md): request validation, one-turn
  orchestration, processors/forms and the source reading order.
- [API/database design](../docs/chatpay-api-db-design.md): compact messages,
  cursor history and the four business tables.
- [Chat OpenAPI](../contracts/chat-service.openapi.json) and
  [integration guide](../docs/chat-service-integration.md): public request/response
  examples, retry and errors.
- [AI OpenAPI](../contracts/ai-service.openapi.json) and
  [provider configuration](../docs/ai-providers.md): Azure/Ollama request shapes
  and image behavior.
- [Liquibase adoption](../docs/database-liquibase.md): existing database upgrades.

POST returns `{chat_id,messages:[user,sami]}`. Opening adds config; history returns
items/next_cursor/has_more. Every SAMI message carries the current typed draft or
null. Historical cards remain snapshots; the latest SAMI message owns the editable
form. Draft ID/version protects EDIT_DRAFT actions. There are no block renderers,
option selections, amount suggestions or separate active-draft markers.

## AI and business data

Azure calls the business endpoint `POST /internal/ai/v1/understand`; it is not an
Azure OpenAI endpoint. AI_INTERNAL_KEY is required for Azure. The local profile
can import ignored `.local/ai-remote.env` from the repository or module working
directory. AI_PROVIDER=ollama selects native `/api/chat`; OLLAMA_BASE_URL and
OLLAMA_MODEL are independent of the Azure URL/key. No Azure credentials are sent
to Ollama, no provider switch occurs on failure, and no AI mock runs in the app.

TEXT/IMAGE calls AI once. Requests contain the current message/image and minimal
state-only draft context, omitting owner, tokens, contacts, balances and stored
account values. Typed candidates keep evidence/from and are checked against the
current text or image description. Chat performs supported-bank checks, official
name lookup, missing-field checks and balance/limit rules. Banking data comes from
the [HTTP banking mock](../docs/banking-mock.md) or the configured fixture adapter.

Images are forwarded as received after PNG/JPEG size and dimension validation.
Azure may return decoded payment details in image.qr_transfer; Chat does not run
a QR decoder or recover a draft from local QR data when AI fails. Ordinary image
text supports transfer and topup extraction when the provider can read images.
History stores media-type metadata, not original image bytes. There is no temporary
image store or image-failure counter in the current runtime.

Common settings are CHAT_PORT, AI_TIMEOUT_MS (17000), TURN_TIMEOUT_MS (25000),
IMAGE_LIMIT_BYTES (2097152), SAMI_ENABLED and IMAGE_ENABLED. PNG/JPEG dimensions
are capped at 4096 per side and 16 million pixels. Database profiles and AI
provider selection are independent; see application.yml and the profile YAMLs.

## Persistence and retry

The first short transaction locks the session and records a user message/PENDING
turn. AI and banking HTTP calls run after commit. The second transaction checks
the active session, attempt token/deadline and base draft ID/version before saving
the SAMI message, current draft and replay response. Session keeps only a pointer
to the active draft; transfer_draft stores one current row per draft. Message
snapshots and completed replay JSON remain immutable.

Retry the same client_msg_id and payload after a lost response. Completed turns
replay the same result; changed payloads conflict. A live PENDING attempt blocks
new messages. Once expired, the original request can claim a new attempt while
its base still matches. Closing a session fails pending turns and fences late
completion. History uses sequence-based keyset pagination with stable message IDs.

## Verification

`mvn verify` covers in-process HTTP AI stubs and JPA/H2 integration, including
typed extraction, forms, replay, history, ownership, row locking and attempt/version
fencing. Stubs are test-only. These checks do not establish live Oracle or Azure
availability. Current command results and infrastructure limits are recorded in
the root README; older audit/review records are historical.

Swagger UI is `/swagger-ui/index.html`; OpenAPI is `/v3/api-docs` or
`/v3/api-docs.yaml`. The public contract is packaged from the contracts directory.
