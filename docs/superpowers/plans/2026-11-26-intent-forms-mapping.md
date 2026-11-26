# Explicit intent DTOs and business forms

**Goal:** Make transfer/topup candidate mapping and missing-field rules explicit in code while preserving the existing wire contract and database behavior.

**Design:** Keep UnderstandResponse as the Azure wire envelope (the upstream field is intent). Pure AiIntentMapper methods project candidates into TransferAiFields and TopupAiFields after routing. Processors still validate evidence before changing drafts. TransferForm and MobileTopupForm are immutable business snapshots used for completeness checks and public view mapping; they introduce no new persisted state or API wrappers.

- [x] Add tests for typed candidate projection, form completeness and derived versus customer inputs.
- [x] Add intent DTOs/mapper; use typed accessors in both processors.
- [x] Extract the two forms, reuse them in completeness checks and public draft views.
- [x] Run full Java verification and FE/Node regression checks; document field ownership and extension points.

**Constraints:** Keep candidate evidence/origin, QR precedence, ambiguity handling, correction, policy, source lookup and replay semantics. Preserve conditional beneficiary-name/reference requirements, missing-field order, topup provider lookup, public JSON shapes and Liquibase schema. Unknown intents and QR fallback retain their existing router handling. No generic dynamic form engine or payload Map is added.

**Validation:** Focused tests first failed because the new form/mapper types did not exist; all four passed after implementation. Full Maven verify: 168 tests, zero failures/errors; final formatter check passed. FE: 47 tests and production build passed. Node: 13 tests passed. Secret scan passed. No live service restart or database migration was needed.

**Independent review:** No actionable issues found. Verified equivalence of missing-field predicates/order, evidence checking, correction/ambiguity, lookup/policy, QR fallback, routing and JSON/replay shape.
