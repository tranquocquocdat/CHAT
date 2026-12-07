# ChatRepository Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reduce unnecessary draft/history reads and keep transaction code focused on persistence, without changing Mobile/AI contracts or business behavior.

**Architecture:** Separate active-session authorization from loading the active draft. TransactionResultService retains the approved historical snapshot it already read before the remote lookup, and passes it to commitResult. Commit rechecks owner, draft ownership/type, snapshot version/status, terminal/pending state and replay while holding the session lock. ChatResponses owns snapshot-to-domain and receipt mapping.

**Tech Stack:** Java 21, Spring Boot 4.1.1, Spring Data JPA/Hibernate, Liquibase, JUnit, H2 test databases.

**Spec:** User-approved three-point review in this conversation; docs/typed-chat-flow.md and docs/draft-lifecycle-design.md define existing behavior.

## Global Constraints

- Work on main; preserve all existing uncommitted changes and running services/IntelliJ.
- Keep four tables, applied migrations, OpenAPI, Mobile/AI DTOs, payloads and error codes unchanged.
- Keep row locks, short transactions, no transaction across remote HTTP, payload hash, attempt/base-version fencing and keyset pagination.
- Result callbacks can complete historical versions/closed sessions without changing a newer active draft.
- Historical message snapshots remain immutable in storage. The approved DTO stays local to the service call and is not mutated or accepted from Mobile.
- No new repository/service framework, cache, generic abstraction or runtime dependency.
- Verify in .local/chat-repository-build, without cleaning or modifying the IDE target directory.
- No commit or restart requested.

## Review Focus

- History/replay keep owner and ACTIVE-session checks without loading the current draft.
- Reusing a snapshot must not skip owner, target draft, executed version/status or transaction-data checks at commit.
- Duplicate/concurrent callbacks still create exactly one result and preserve replay/hash rules.
- Late callbacks and sessions closed during lookup retain existing behavior.
- Mapping preserves transfer/topup fields, receipt amounts, fee/total and UTC timestamps.

## Task 1: Separate session authorization from active-draft reads

**Files:** ChatRepository.java; JpaPersistenceTest.java.

**Interfaces:** sessionForCustomer returns the authorized active ChatSessionEntity; a private activeDraft helper returns the existing Chat record only for start/finish/startEdit.

- [x] Add a real-DB query-budget regression: current-format history/replay retain their responses while loading zero TaskDraftEntity rows.
- [x] Run it against the current implementation and record the failing draft-load count.
- [x] Change the session helper and load the active draft only where the mutation needs it.
- [x] Run JpaPersistenceTest and confirm owner isolation, cursor, retries and worker fencing remain green.

## Task 2: Reuse approved snapshots and move response mapping

**Files:** ChatRepository.java, TransactionResultService.java, ChatResponses.java; DraftLifecycleTest.java; docs/typed-chat-flow.md and docs/verification.md.

**Interfaces:** commitResult replaces its draft-id argument with the approved DraftView. Its only production caller passes the snapshot returned by executedSnapshot. ChatResponses.fromSnapshot and ChatResponses.transaction perform existing mappings.

- [x] Add a real-DB regression that resets Hibernate statistics at the trusted lookup boundary and asserts zero historical ChatMessageEntity loads during a fresh result commit.
- [x] Reproduce the current repeated-history-read failure before implementation.
- [x] Pass the approved snapshot through sync; keep all write-time ownership, identity, status, verified-data and concurrency checks inside commitResult.
- [x] Move existing snapshot/receipt construction to ChatResponses without changing values or JSON.
- [x] Verify lifecycle tests, including historical/closed sessions, retries, mismatched results and concurrent callbacks.
- [x] Run fmt:format verify, verify unchanged contract snapshots and inspect the scoped diff.
- [x] Obtain a fresh read-only review; reproduce/fix material findings and rerun affected checks if needed.
- [x] Update documentation with measured query reductions, exact verification and remaining Oracle-performance limits.

Final: 241/241 tests pass, 122 contract snapshots unchanged, clean whitespace check and independent review with no material findings. Legacy marker reconstruction remains in StoredChatJson; query budgets above apply to the current-format/new-result fixtures. Oracle production performance is not benchmarked. No commit or restart.
