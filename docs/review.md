# Independent implementation review

> Historical review record. Findings and validation below describe earlier
> implementations, including features since removed. Current behavior is defined
> in [the typed chat flow](typed-chat-flow.md) and
> [API/database design](chatpay-api-db-design.md).

## Follow-up — 2026-11-16 SRS and Spring AI

A fresh independent reviewer read the final source against the approved draft-stage design and plan; no Git baseline exists. Three P2 findings were returned:

- Negated cancellation/person named Huy triggered folded substring cancellation. Mock and Chat now require a whole affirmative cancellation command. Tests reproduce all three original examples before the fix; named unsupported recipients start a fresh incomplete draft.
- Partial verified bank/account input retained obsolete beneficiary choices. The text path now invalidates these choices, matching typed edits; the VCB-only reproduction fails before and passes after the fix.
- Invalid bank evidence could emit an unsupported-bank notice that erased an existing bank. Unsupported-bank handling now requires evidence and candidate to resolve to the same known unsupported fixture bank; rejected evidence leaves existing data untouched.

All material findings were fixed in one regression wave. Root final validation: Java56, mock14, frontend20 pass plus frontend build and 13-group actual HTTP smoke. Declined-to-judge areas remain explicitly unverified: live Oracle/Redis multi-instance, browser interactions, unavailable upstream generated contracts, real AI/transfer/MFA. They are not claimed by local tests.

## Follow-up — 2026-11-16 response mapping

Reviewed new response catalog/presenter, verified candidate choices, React readiness and supplement UI. Two new findings were independently identified:

- **P1, fixed:** beneficiary options replacing amount options retained `_option_field=amount`, so selecting a beneficiary attempted to parse a missing amount value. Installing beneficiary options now clears the option field, retaining queued amount choices for after recipient selection. A failing regression reproduced the stale field; the final Java suite passed.
- **P2, fixed:** explicit recipient correction retained `_origin=beneficiary` and emitted TB-03 beside a new-recipient warning. Applying verified explicit destination fields now changes origin to text, while amount-only continuation retains QR/contact origin. A failing regression reproduced TB-03; the final test and HTTP smoke pass with the corrected reply.

No further concrete frontend/ready/version/default regression was identified by inspection. The reviewer did not run concurrent tests. Root verification: 37 Java, 12 frontend, 8 mock tests pass, plus real HTTP smoke. Prior AI mapping findings (source evidence/envelope/relation/image-error gates) are explicitly deferred by user and not resolved in this update.

## Original review — 2026-11-15

Reviewed on 2026-11-15 against `AGENTS.md`, `docs/team-contract.md` and `docs/source-audit.md`. This is a source review of the newly created project; the checkout did not have a Git baseline. The reviewer did not run builds or tests while implementation agents were running their checks.

## Findings

### P1 — Bare account numbers were also interpreted as transfer amounts (fixed)

Location: `ai-mock/server.mjs:30` and account candidate handling at `ai-mock/server.mjs:41`.

Reproduction: use `demo-empty`, send `Chuyển mẹ tiền chợ`, then `Vietcombank`, then `0123456789`. The task was missing both account number and amount. The original mock treated any bare numeric reply as an amount whenever `missing` contained `amount`, while also emitting that reply as the missing account number. Chat correctly verified both candidates against their literal evidence and consequently displayed a complete transfer for **123,456,789 VND**, although the user had only supplied the account number.

The corrected mock accepts a bare numeric amount only when the current requested field is amount. The root agent reports that a regression first reproduced the erroneous amount and that the corrected mock suite passes 8 tests. The reviewer re-read the corrected guard in `server.mjs`.

### P2 — Metadata validation could use a plaintext ImageIO disk cache (fixed)

Location: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/service/ChatService.java:48`.

The original validation opened an image with `ImageIO.createImageInputStream(...)`. With ImageIO's default disk cache enabled, the returned input stream can cache plaintext image bytes under the JVM temporary directory before the encrypted image store runs. That bypassed the requirement that temporary stored image data be encrypted, even though the main image processing path used AES-GCM correctly.

The current code explicitly constructs `MemoryCacheImageInputStream`, matching the decoder's memory-only approach. The reviewer confirmed this correction in the source. No new test execution was performed by the reviewer.

### P2 — Explicit recipient input left an obsolete beneficiary selection active (fixed)

Locations: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/feature/transfer/service/TransferProcessor.java:48`, `:69` and `:103`.

Reproduction: use `demo-duplicate`, send `Chuyển mẹ tiền chợ`, then send `VCB STK 0123456789 500k`. The second message continues the existing draft, supplies one verified destination and resolves its official name. However, `_options` from the first message is removed only by ACTION or QR handling, so the old beneficiary choices remain active. `render` computes `ready` without excluding active selection. The resulting response can have `phase=NEED_SELECTION` together with `draft.status=PENDING_CONFIRM`, `missing_fields=[]` and a UI slip marked complete.

Clear obsolete beneficiary options after a verified explicit recipient resolves, and make ready status require that no unresolved selection remains. Verify that the response has `ENOUGH_INFO`, no `option_list`, the requested account and the official lookup name. Also verify that obsolete option references are rejected after this change.

Resolution: the backend now clears obsolete options after explicit destination lookup succeeds and excludes active selection from ready status. A failing backend regression first reproduced this case. The updated Java suite passed, and the final HTTP smoke through Vite returned `ENOUGH_INFO` without an option list for the exact reproduction above.

### P1 — Alias matching overwrites a verified explicit recipient correction (fixed)

Locations: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/feature/transfer/service/TransferProcessor.java:48` and `:57`.

Reproduction: use `demo-alice`, send `Chuyển mẹ tiền chợ`, then send `đổi mẹ sang MB STK 0000123456 500k`. The mock returns a continuation/correction with verified MB bank, account `0000123456` and amount `500000`. Chat first applies that explicit destination, then sees the word `mẹ` and unconditionally replaces it with the saved mother's Vietcombank account `0123456789`. It can consequently return a complete draft for `NGUYEN THI LAN` even though the user's verified correction specified the second fixture, whose lookup name is `TRAN THI MAI`.

Establish deliberate precedence or conflict handling between verified explicit destination fields and alias matching. At minimum, alias resolution must not silently overwrite an explicitly supplied verified bank/account pair. Add a regression that checks the final bank, account and official name for this exact correction.

Resolution: local alias resolution now applies only when the AI response supplies no explicit bank/account candidates. The backend observed the regression fail with the old Vietcombank account, then pass after the fix. The final HTTP smoke verified `970422`, `0000123456`, `TRAN THI MAI` and `ENOUGH_INFO` for this exact correction.

## Other checks by inspection

- Each business mutation locks the session row; ownership and active-session checks cover send, history and close. Other owners receive the same missing-session response.
- Turn uniqueness, canonical payload hashes and stored replay responses preserve the server message IDs. Reclaiming an expired attempt reuses its user message, while the attempt token, deadline and draft version fence stale completion.
- Remote HTTP work occurs outside the short persistence transactions. Closing a session prevents an older completion from writing.
- Redis lease acquisition uses a token and expiry; release is conditional on the same token. Oracle remains authoritative for persisted state.
- History queries use the per-chat sequence, `limit + 1`, descending retrieval and ascending response order. Cursors are validated against the session and an existing sequence. The Oracle SQL and migration were reviewed without execution.
- Frontend generation checks fence late open, send and history responses. Retry preserves the payload and client ID; merging uses stable server IDs and user client IDs. The integration fix that strips presentation text from ACTION payloads is present in `frontend/src/chat-state.ts`.
- The backend now clears an existing amount when verified amount candidates disagree, preventing a formerly complete draft from remaining ready after an ambiguous correction.
- Compose, Dockerfiles and local startup/stop scripts were reviewed. The Oracle/Redis path is explicit and separate from the H2/local fallback.

## Validation limits

No live Oracle or Redis daemon and no browser session were available during this review. Unit/API tests using H2 and HTTP smoke against the separate AI mock are useful evidence for the exercised paths, but they do not establish Oracle migration execution, distributed multi-instance behavior or actual browser layout/scroll behavior. Actual commands and results belong in the final verification record.
