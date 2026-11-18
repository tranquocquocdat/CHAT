# SacomPay mock snapshot implementation plan

> **For agentic workers:** Use superpowers:executing-plans to implement task-by-task. No Git metadata exists in this workspace.

**Goal:** Use the user-supplied bank, saved-beneficiary and name-inquiry datasets as offline demo fixtures for local Java Chat with remote AI.

**Architecture:** Capture authenticated public mock responses once as UTF-8 resources, never persist bearer tokens. Select the `sacompay` dataset by default, with `legacy` available for the original isolated regressions. Chat matches aliases locally and resolves names by the exact bank/account pair; AI receives no saved-beneficiary list or transfer history. Source accounts/balances stay fictional.

**Scope:** 23 banks (22 transferable; EWDEMO unsupported), 8 saved beneficiaries including duplicate Anh Nam, 63 name-inquiry accounts. Preserve leading zeros and virtual alphanumeric accounts. Handle BLOCKED/RISK_WARNING as unsafe drafts; static SLOW_INQUIRY does not simulate remote delay. TRANSFER_FAILED is only a transfer-stage scenario, outside this draft-only demo. Do not introduce live catalog calls per turn.

## Tasks

- [x] Capture complete snapshots with `scripts/refresh-demo-fixtures.mjs`; reject partial pagination.
- [x] Write failing fixture/processor tests for new Mẹ account, all supported banks, exact bank/account lookup, duplicate/empty/unknown aliases, unsupported banks, risky accounts and virtual account strings.
- [x] Load the selected fixture resources, map providerCode -> bankNapasCode, replace the hardcoded mẹ matching with verified local nickname matching, preserve legacy regression dataset.
- [x] Update shared account validation/UI/contracts for alphanumeric account identifiers; test the genuine QR parser and typed edit behavior.
- [x] Run Java, frontend and mock suites, package, restart in sacompay+remote-AI mode and smoke the two-turn mother flow, duplicate selection, lookup, bank options, replay and QR.
- [x] Document dataset selection, provenance, refresh command and validation limits; complete a code review.

## Review focus

- Never use beneficiary labels as the official lookup name.
- Different bank codes with the same account string must resolve independently.
- Alias matches require word boundaries, support accented or unaccented spelling, and must not confuse “lần” with nickname “Lan”.
- Unsupported EWDEMO, blocked/risky accounts and unknown pairs must not become ready drafts.
- All snapshots are fake data from the public mock; no JWT, passcode or AI key belongs in resources or the browser bundle.

## Execution record

- Ruling: preserve a selectable legacy dataset, but default the app/start script to sacompay, as the user explicitly requested these API datasets as mock data. Existing regressions opt into legacy.
- Ruling: extend account validation to alphanumeric strings with a digit (6–34 for text/edit, 1–34 in QR structural validation), because real mock data includes virtual IDs. Do not invent source account/balance APIs.
- Ruling: accept full-sentence AI amount evidence only after independent unambiguous monetary parsing. Remote AI actually returned the entire “Chuyển Anh Nam 500k” sentence; rejecting it left amount empty. Evidence containing unexplained digits remains rejected; explicitly labelled account IDs are excluded. This conservatively asks again for some complex numeric evidence.
- RED observed for catalog/mother/alias/virtual behavior, QR virtual parsing, frontend virtual edits, expanded mock extraction and sentence amount evidence. A reviewer found mixed explicit-unit/bare-amount ambiguity; reproduced RED, fixed and verified GREEN.
- Final verification: Java verify64 tests/JAR, frontend39 tests/build, mock15 tests; expanded HTTP smoke passed with both local mock and remote AI. Final running mode is sacompay + remote AI. No Git metadata, live Oracle/Redis or browser UI verification.
