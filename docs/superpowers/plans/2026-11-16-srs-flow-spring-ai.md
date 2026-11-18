# SRS flow + Spring AI implementation

Spec: [design](../specs/2026-11-16-srs-flow-spring-ai-design.md). User selected the draft-only approach on 2026-11-16. Execute in the current workspace, then independent final review. No Git repository exists; record verification instead of commits.

## Global Constraints

Java 21, Boot 3.5.x, React, Oracle business state, Redis leases, separate HTTP mock. No real transfer/MFA. Preserve replay/ownership/history fencing. Never disclose owner/JWT/source account/beneficiary records to AI. Text 500 characters, image default 2 MiB PNG/JPEG. Configurable demo policies explicitly labelled fake.

## Review Focus

- Request/response schema shape and coercion failures: typed envelope + malformed HTTP tests.
- Cancel/unsafe/other must not resurrect or silently overwrite a previous draft: processor and persistence tests.
- A typed EDIT_DRAFT must revalidate policy and reject stale versions before remote work: API tests.
- Image candidates require a current image and verified evidence/status: processor tests.
- Retry/history must retain stable IDs, original locale and active-draft marker: API/frontend tests.

## Task 1: AI contract, mock and amount parsing

Files: scripts/generate-contracts.mjs, contracts/, ai-mock/server.mjs and test/, AmountParser.java/Test.
Produces: history.text; secondary objects; safety.location; state-only task.fields; stateless fixture outputs with new/continue/other, fill/correction/new_recipient/cancel/none.
- Write failing tests for first-turn 500k, 1tr2/12tr5/2 củ, unrelated/none/cancel/new-recipient, account-vs-amount and strict request shapes.
- Run mock and parser tests RED. Implement whole-token amount parsing and context-aware fixture behavior; regenerate schema/fixtures.
- Run mock/parser tests GREEN.

## Task 2: Spring AI integration

Files: pom.xml, AiClient.java, UnderstandModel.java, AI DTOs and tests.
Consumes Task 1 schema. Produces Spring AI Model adapter retaining AiClient.Answer API.
- Add failing HTTP tests for numeric schema_version as string, malformed fields, wrong request ID, missing language, HTTP codes and timeout.
- Implement Spring AI ModelRequest/ModelResult/ModelResponse DTO wrapper and typed validation/transport; keep timeout and internal headers, response extension tolerance.
- Run AI tests and dependency build; prove AiClient invokes the model and preserves request privacy.

## Task 3: SRS flow, editing and fixture policies

Files: TransferProcessor, DraftPresenter, ChatRepository, ChatService, Fixtures, ChatCopy/locale support and tests.
Produces: CHAT/NEED_EDIT phases, active_draft marker, typed EDIT_DRAFT, fixture K1–K5.
- Write failing regressions for other/none/cancel/new-recipient, image evidence and prompt gates, stale EDIT_DRAFT and no AI call, amount policy, balance/limits/risk and cancellation persistence.
- Implement state machine, explicit close persistence and active marker. Add source/account policy fixtures, revalidation for text/actions and safe lookup.
- Set text/image defaults and availability config. Repair the four pre-existing locale failures through message catalog/controller locale handling, preserving replay.
- Run all Java tests GREEN.

## Task 4: React SRS forms and active state

Files: frontend/src/types.ts, chat-state.ts, response-model.ts, ChatPanel.tsx and tests.
Consumes Task 3 response/config. Produces EDIT_DRAFT, marker-based stale gating, readiness and 500 character composer.
- Write failing tests for EDIT_DRAFT payload, risk/cancel closing current draft, late history not reactivating old draft and unavailable session.
- Implement form edit/supplement and source choice, active marker handling, CHAT/NEED_EDIT and configured limits.
- Run frontend tests/build GREEN.

## Task 5: End-to-end verification and docs

Files: scripts/smoke.mjs, README.md, docs/team-contract.md, source-audit.md, chat-response-matrix.md, verification.md.
- Extend smoke to cover amount grammar, action editing, policies, other/none/cancel and stable replay/history marker.
- Run Maven verify, mock tests, frontend tests/build and actual HTTP smoke with short mock timeout.
- Independent review of final source; fix material findings with RED→GREEN tests. Record exact results and infrastructure limits.
