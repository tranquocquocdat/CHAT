# Handler Index Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Select a business handler by intent without scanning every strategy on each turn.

**Architecture:** Spring still injects List<ConversationHandler>. Build a read-only LinkedHashMap<String, ConversationHandler> once in the registry constructor, retaining registration order and fail-fast uniqueness checks. Cache the ordered enabled-intent catalog and use get for per-turn lookup.

**Tech Stack:** Java 21, Spring, JUnit.

**Spec:** User requests faster strategy selection as the number of strategies grows. Existing registry behavior and docs/feature-architecture.md define compatibility.

## Constraints / review focus

- Main branch, preserve existing dirty changes; no commit/restart/IDE target changes.
- No API/AI DTO, database, handler decision/action or intent normalization changes.
- Null/unregistered lookups remain Optional.empty; blank/null/duplicate registrations fail.
- Keep enabled-intent order and exactly one unknown, including if unknown is registered.
- Read-only index/catalog after startup; typed internal map only, no untyped payload.
- Expected lookup cost O(1) under normal hash distribution; no end-to-end latency claim.

## Task 1: Index existing handlers

Files: ConversationHandlerRegistry.java and ConversationHandlerRegistryTest.java; feature-architecture.md, typed-chat-flow.md, verification.md.

- [x] Add a real registry regression with 500 handlers: repeated known/unknown lookups and catalog reads must not re-read handler intent metadata after startup; preserve results.
- [x] Observe RED against the list implementation; pin null lookup and registered-unknown compatibility.
- [x] Build the index/catalog once; keep public constructor/find/enabledIntents signatures.
- [x] Run registry/orchestrator/resolver tests, then fmt/verify in .local/handler-index-build.
- [x] Verify unchanged contract snapshots, scoped review and documentation. No timing benchmark or new dependencies.

Final: 243/243 BE tests pass; metadata-read regression RED 7500 -> GREEN 0 after startup; 122 contract snapshots unchanged. Independent review found no source defect; corrected documentation ownership of unknown. No commit or restart.
