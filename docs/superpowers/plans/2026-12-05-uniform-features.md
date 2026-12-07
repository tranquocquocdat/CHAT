# Uniform Feature Structure Implementation Plan

> Execute inline with superpowers:executing-plans.

**Goal:** Give transfer/topup the same six-file core and processing lifecycle, preserving every existing wire/storage behavior.

**Design / scope:** User requested consistent file structure, file counts and flow for future features. Each feature has exactly six root files named <Feature>Processor, DraftUpdater, ReplyComposer, Form, DraftState, AiFields. Business-specific helpers go under support (not placeholder counterparts). Keep TransferDraftState and rename MobileTopupProcessor/Form/Draft to TopupProcessor/Form/DraftState. DraftState avoids collisions with generated OpenAPI TransferDraft/TopupDraft, so no new long qualified class paths are needed. Generated Mobile API models and persisted discriminators remain unchanged.

**Flow:** Processor.process creates/copies state and calls updater.applyAi; Processor.edit validates, copies and calls updater.applyChanges. Both converge on resolve for external lookup, form completeness, policy/status/progress and reply. Updaters never decide lifecycle or policy. Keep existing public process/edit signatures and call ordering, including source retrieval and validation. Keep mapper projection/QR rules as-is. Do not introduce shared base classes, generics, registries or empty handlers.

**Constraints:** Main, preserve existing dirty work. No commit/restart/IDE target changes, secrets, new dependencies, API/AI DTO/DB contract or applied migration edits. Drafts/AiFields serialization annotations remain identical.

## Task 1 — Standardize the two features

- [x] Snapshot scoped handwritten source/tests before changes; existing full suite is green at 287 tests.
- [x] Add a layout regression asserting the same six-file role set in both feature roots. Observe it fail before implementation; keep existing forbidden old package checks.
- [x] Rename internal classes and move support helpers, update only required imports/usages. Preserve Java migration sources and generated code.
- [x] Add TopupDraftUpdater; move both form-application bodies into applyChanges. Match method order in both processors: process, edit, resolve, feature-specific helpers. Keep copied-state semantics and IO ordering.
- [x] Run layout tests then full fmt/verify in .local/uniform-features-build. Check 122 protected contract snapshots and diff whitespace.
- [x] Independent read-only review against pre-task snapshots; update architecture/structure/typed flow docs and provide a reusable feature template description. Complete verification record.
