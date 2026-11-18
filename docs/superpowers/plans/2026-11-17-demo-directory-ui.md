# Demo directory UI plan

> **For agentic workers:** Use superpowers:executing-plans; implement inline and request a final review. This workspace has no Git metadata.

**Goal:** Display the same demo banks and saved beneficiaries that local Chat uses, with search and copy actions, so the user can prepare chat examples easily.

**Approach:** Add an authenticated read-only catalog endpoint available only in local/demo profiles. Return only bank identifiers/display data and the selected fake owner's saved-recipient details, never JWTs, source balances or transfer history. Render a full-width directory card in the existing dashboard, with separate recipient/bank views. Search is accent-insensitive; copy preserves string account IDs and reports clipboard failures. Each profile change remounts the loader and aborts stale requests. These controls do not send a chat turn or execute a transfer.

**Dataset:** Use the selected fixture adapter, including sacompay/legacy, demo-empty and demo-duplicate. Show all banks and mark unsupported entries. Keep provider codes distinct from Napas BINs. The local fixture directory is only shown in local Chat mode; Azure Chat continues to use its own remote data.

- [x] Add failing API tests for auth, profile scoping, no-store and read-only behavior.
- [x] Add a failing browser regression for loading the directory, finding Mẹ/Anh Nam and banks, copying exact account strings and switching profiles.
- [x] Implement typed catalog DTO/controller and fixture projection; document the demo-only OpenAPI endpoint.
- [x] Implement the directory loader, search, responsive card and copy feedback in React.
- [x] Run Java/frontend suites and builds, restart remote-AI demo, and test desktop/mobile interactions against the real local endpoint.
- [x] Review the change, inspect screenshots and update README/verification.

**Verification:** Java verify 66 tests/JAR; frontend 40 tests and production build; live Chrome directory checks passed at 1440×1000 and 390×844. Auth test first failed with 404 and browser test first failed on absent directory. Review found that legacy MBB copy values were not resolvable; reproduced a failing regression, accepted the alias and verified every supported displayed provider code in both datasets. Final review has no remaining important finding. Final runtime uses sacompay + remote AI; only the local UI was updated.
