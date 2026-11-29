# Demo Business Handoff Implementation Plan

**Goal:** Ask customers for missing data and hand ready drafts to a React demo confirmation screen.

**Architecture:** Server-owned status/missing_fields remain authoritative. ChatController opens
confirmation only on a newly completed POST with a valid ready draft; a per-session draft/version
set prevents history/replay from reopening it. Returning to chat preserves the session and form.
Confirmation is local-only and explicitly does not execute a payment or phone topup.

**Tech Stack:** Existing React/TypeScript/CSS; no new runtime dependencies, API or DB migration.

**Approved scope:** User selected a React demo confirmation screen on26/11/2026. Transfer and
topup are supported. Figma confirmation reference:9023:63228. Device chrome and data-bound bank
logos are adapted for web/current business data. Keep current happy-case APIs and retry protections.

## Tasks

- [x] Add failing tests for completeness, safe missing-field copy, auto handoff, manual reopen,
  history/replay dedupe, return/edit, close and session isolation.
- [x] Add business-flow helpers and missing-data message component; integrate both draft cards.
- [x] Extend ChatController with confirmation state and explicit navigation methods.
- [x] Implement BusinessConfirmation from Figma reference and wire App/chat CTA.
- [x] Run FE suite/build and browser flows for transfer/topup, edit and history; inspect screenshots.

## Review focus

Missing account-name/provider data must request correction of lookup inputs, not invented values.
PENDING_INPUT with complete-looking data must never navigate. New versions may navigate once;
the same version cannot be reopened by retry/history. Confirming the demo must not call a financial
endpoint or pretend that money moved. Navigating back or closing must retain/clear the right session.
