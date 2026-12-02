# SAMI ChatPay Implementation Plan

> **For agentic workers:** Use the supplied AGENTS.md as the binding specification. Track completed work and verification below; no Git repository exists initially, so do not fabricate commits or worktree state.

**Goal:** A working chat demo from React through Java to a persisted, reviewable transfer draft.

**Architecture:** Chat owns business state and calls a separate HTTP AI fixture server outside database transactions. Oracle and Redis are the demo infrastructure; local/H2 is a separately labeled verification path.

**Tech Stack:** React/TypeScript/Vite, Java 21/Spring Boot/JDBC, Oracle, Redis, Node HTTP mock, ZXing.

**Spec:** `AGENTS.md`, `docs/superpowers/specs/2026-11-15-sami-chatpay-design.md`, `docs/source-audit.md`.

## Global Constraints

- No money movement, real credentials or AI integration.
- Client retry reuses the same ID and immutable payload; Oracle owns replay.
- Session ownership on all endpoints; auth fixtures only in explicit demo/local profiles.
- AI context excludes authentication, customer identity, source accounts and contacts.
- Real QR image fixtures, strict evidence validation, encrypted temporary storage and cleanup.

## Review Focus

- Slow/expired workers must not overwrite a reclaimed turn or a closed chat.
- Same timestamps/new messages must not break history or duplicate UI messages.
- Ambiguous recipients and changed draft versions must invalidate stale actions.
- QR conflicts/unverified AI output must not silently produce a confirmable draft.
- Late responses after switching sessions must not reappear in the UI.

## Tasks and file ownership

1. Backend (`sacompay-chat-service/`): create API, security, migrations, fixtures, HTTP AI adapter, leases, orchestration and meaningful integration/unit tests. Write failing business tests before implementation and run Maven checks with Java 21 and workspace-local Maven cache.
2. Frontend (`frontend/`): create responsive banking demo, popup and block renderer; implement immutable retries, deduplication and scroll preservation with targeted behavior tests. Run tests and production build.
3. Root integration (`ai-mock/`, `contracts/`, fixtures, Compose, scripts, README): create strict HTTP fixture AI and fixture tests, contracts and Oracle/Redis launch path; run local HTTP smoke workflow.
4. Independent review: inspect actual code against AGENTS; fix significant findings and run relevant checks; document unavailable infrastructure honestly.

## Progress

- Context inspected: only AGENTS.md exists; Java 21/Node 22/Maven available, Maven currently defaults to Java 17; Docker daemon unavailable.
- Design follows the architecture already chosen in the supplied user instructions. Implementation proceeds under that authorization without an additional approval gate.
- Backend implemented and verified: JDBC two-transaction persistence, owner/deadline fencing, Oracle/H2 migrations, Redis/local leases, strict evidence validation, fixture adapters and real QR/image handling.
- Frontend implemented: immutable retry state, message merge, cursor prepend, late-response fencing, block rendering, local images and responsive UI. 6 behavior tests and production build pass.
- Root integration implemented: strict separate HTTP mock (8 tests), authored OpenAPI/fixtures, real QR PNGs, Compose, local scripts and README.
- Independent source review completed in `docs/review.md`; all four findings fixed with regression evidence. HTTP smoke passes all 10 groups through Vite → Chat → HTTP AI mock.
- Infrastructure limit: Docker daemon and connected browser unavailable; Oracle/Redis multi-instance and visual/DOM QA remain unverified. Details in `docs/verification.md`.
