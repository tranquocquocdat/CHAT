# Phone top-up UI and contract alignment

User requested Figma UI alignment and request/response review. Supplied node
9522:22522 is the electricity-bill page. The same file contains phone top-up
page 8238:43316, section 8319:164864. High-fidelity contexts and screenshots were
obtained for 8329:181848 (missing phone/amount) and 8650:234041 (amount choices).
Other context requests were blocked by the Figma View-seat call quota.

- Reuse the chat shell, native local assets and typed draft model.
- Match missing-information copy and the three-column denomination card.
- Default amount remains a hint, never a submitted choice or selected checkmark.
- Show denomination choices once phone/provider are resolved; clicks populate
  the composer and send normal TEXT with a new UUID. Preserve history/retry.
- Keep the existing business review until its Figma context can be read; do not
  infer payment execution/MFA or add a new API from static design metadata.
- Check current OpenAPI, DTOs, Postman requests and real API happy paths; correct
  outdated documentation and add coverage for the changed visible states.
- Build frontend/backend as needed; test against separate DB/ports. Do not stop
  or restart the developer's IntelliJ process.

Verified:

- Frontend: 61 tests passed and production build succeeded.
- Java: MobileTopupProcessorTest 13, SwaggerContractTest 5 and ApiResponseMapperTest
  2 passed. Maven package succeeded; no schema migration was added.
- Six Postman regression checks passed; all generated topup scripts compile.
  Collections now have 15 folders/77 requests (ChatPay), 6/29 (Topup).
- Isolated Spring + banking HTTP mock + actual Azure integration passed at
  375/1440px: missing phone/amount, phone first, three-column card, native assets,
  explicit choice shown in composer, same draft, typed ready state, exact replay,
  history and hidden historical choices. Test database/ports were separate.
- API smoke passed supplement, one-shot and original-image topup; each also
  checked ACTION edits, carrier/fee/total, version and history.

Screenshots: `.local/figma-topup-missing-{375,1440}.png` and
`.local/figma-topup-denominations-{375,1440}.png`.
Contract audit: existing request/response fields are sufficient; only reply text
and frontend display conditions changed. No new endpoint or DB field is required.
Remaining: exact Figma business-review comparison blocked by MCP quota; real
carrier lookup (including number portability), execution and MFA require upstream
contracts. No claim is made that the existing review screen matches that frame.
