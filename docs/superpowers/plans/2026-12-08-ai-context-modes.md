# AI context modes implementation plan

> Final scope: user requested removal of BASIC and the mode setting. Runtime now always sends bounded full context. The two-mode design and benchmark below are historical; current behavior is documented in docs/ai-context-modes.md. No DB/Mobile contract change.

**Goal:** Select BASIC or FULL from `chat.ai.context-mode` in YAML, without changing Mobile or database contracts.

**Approved scope:** BASIC preserves the existing payload. FULL sends available draft values and up to two previous conversation turns. No new table/migration, image-description persistence, provider or intent is introduced.

**Architecture:** Extend typed AI request components. ChatService loads bounded history only for FULL after replay/start, before HTTP; mapper projects it to the permitted AI context. The same AI endpoint and business dispatch remain unchanged.

**Constraints:** Work on main; use isolated build output. Never expose credentials, saved beneficiary values, source-account numbers or stored transaction-result cards in AI context. Bank/account/recipient stay state-only because the draft does not persist their provenance. Amount/reference/phone may carry typed values. Missing image descriptions, rejected candidates and source-account aliases are not invented.

## Tasks

- [x] Add failing tests for YAML default/FULL/invalid mode, typed BASIC/FULL payloads, history bounds/order/current-turn exclusion, replay and ownership.
- [x] Implement enum configuration, typed field values and bounded history mapping; preserve BASIC wire shape and existing business decisions.
- [x] Document modes and exclusions; add opt-in synthetic-data Azure comparison using the actual Java mapper, alternating BASIC/FULL calls and retaining failures/timing.
- [x] Run focused tests, full clean verify and formatting; review diff for Mobile/DB changes and secrets. Report measured results with sample count and limitations; do not claim a production benchmark.

## Decisions

- Default BASIC; `AI_CONTEXT_MODE` overrides YAML. FULL is all available **permitted context**, not a database dump.
- History contains up to two previous USER turns and intervening SAMI messages; current USER excluded. Read at most 20 previous rows, excluding transaction-result roles. SAMI draft messages use a compact draft summary instead of repeating beneficiary details. No old image bytes are re-sent.
- No automatic retry of benchmark calls; failures count. Keep credentials outside repository. No commit/push requested for this change.

## Verification

Update theo yêu cầu tiếp theo: FULL là mặc định trong YAML từ 08/12; BASIC còn là lựa chọn đối chiếu. Đã đọc lại AI API v10 và ghi ma trận enum/case tại docs/ai-contract-cases.md. Full-default clean verify: 315 tests, 0 failures/errors, 1 opt-in skipped; 8/8 layout/error checks. Đo lại 12 HTTP: không lỗi, FULL median 3139.5 ms nhưng mean 3645 ms so BASIC median 3371 ms/mean 3357 ms; không khẳng định FULL nhanh hơn ổn định.

- Red: focused test compilation failed on missing ContextMode/contextMode and aiHistory before implementation (`.local/ai-mode-red.log`).
- Focused tests: 38 passed before the final options test; final full suite below includes it.
- Full `clean verify`: 315 tests, 0 failures/errors, 1 opt-in benchmark skipped; Java formatting passed (`.local/ai-mode-verify.log`).
- Opt-in Azure benchmark run separately: 12/12 HTTP successes, report `.local/ai-context-benchmark.json`; median BASIC 3243 ms, FULL 2851.5 ms. No production latency conclusion.
- Layout/error catalog checks: 8/8; no Mobile spec, DB schema or migration changes. Read-only review found no important regression; optional scan-limit branch coverage remains a future test improvement.
