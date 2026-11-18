# Chat response mapping implementation

Authority: user asks to finish documented missing-field replies and React mapping while deferring AI integration changes. Sources read live: Mapping v16 (2500788329), one-turn flow v6 (2517860397), SRS FE v3 (2480898317), SRS v4 (2122383948). AGENTS.md retains demo scope ending at a reviewable draft.

## Decisions

- Keep current AI wire/adapter/mock and the deferred AI review findings unchanged.
- Chat owns an explicit response catalog and a presenter for main question, partial draft, notices and ready conditions. React renders this data, including missing/error fields, source badges, amount suggestions and scoped selection lists.
- Always return the partial transfer draft on transfer turns. Ask bank, account, then amount. Official name is lookup-only. Source and transfer content receive demo defaults. Ready requires a resolved official recipient, positive verified amount, default source/content, no unresolved selections or conflicts.
- No contact match is distinct from destination lookup failure. No match explains how to enter a new destination or upload QR; a valid lookup outside contacts adds TB-NEW-ACC-1. Failed lookup marks bank/account for correction and never appears ready.
- Use documented TB messages verbatim where compatible with review-only demo. TB-08 is contradictory in the Mapping catalog, but one-turn §7/C06 assign it to bank question; record this choice. Missing account/amount texts lack confirmed official codes: publish DEMO-ASK-ACCOUNT / DEMO-ASK-AMOUNT, not invented official TB codes. Ready copy omits invitations to execute a transfer in this demo.
- Keep risk/balance/limit/blocked-account and out-of-scope lifecycle rows in the matrix as unintegrated, never infer they were checked from ENOUGH_INFO. No arbitrary financial policy thresholds.

## Work and verification

- [x] Write failing presenter/processor tests for all missing-field combinations, contacts empty/duplicate, failed/successful inquiry, defaults, QR/text/contact ready copies, correction and ambiguity.
- [x] Implement response catalog, state/source metadata and scoped verified candidate choices without changing AI integration.
- [x] Extend React rendering and behavior tests for suggestions, error/warning states and ready gating.
- [x] Update OpenAPI generator and publish a source-linked full response matrix with defaults and deferred cases.
- [x] Run Maven suite/package, frontend tests/build, strict AI mock tests and actual HTTP smoke against updated app; refresh running local demo if available.

No Git checkout exists. Record actual checks in docs/verification.md; Oracle/Redis and browser QA remain infrastructure dependent.

Independent reviewer found stale `_option_field` on beneficiary-option replacement and stale contact origin after explicit recipient correction. Both were reproduced by failing tests, fixed, and passed full verification. A Map.of suggestion block could not receive the persisted draft version; changed to a mutable block and verified through API tests and HTTP smoke.
