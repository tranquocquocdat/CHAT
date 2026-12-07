# Model Package Cleanup Implementation Plan

> Execute inline with superpowers:executing-plans.

**Goal:** Keep only three shared workflow types in model, group banking types, and colocate the transfer-only choice with its feature.

**Approved design:** User approved moving BankInfo, FundingAccount, FundingAccountOption to model/banking; BeneficiaryChoice to feature/transfer/support. Names, fields, methods, annotations and JSON remain unchanged. Generated model/api remains owned by OpenAPI.

**Constraints:** Main, preserve existing dirty work; no commit/restart/IDE target clean, schema/migration/AI/API changes or new abstraction. Existing source tree snapshots and 122 protected contract snapshots provide comparison evidence.

## Task 1 — Relocate four model classes

- [x] Record scoped pre-change source/tests and add a layout regression: model root contains exactly DraftProgress/ProcessedTurn/TaskDraft, banking holds its six types and transfer/support contains BeneficiaryChoice. Observe RED on the current structure.
- [x] Move four files and update imports/usages, including former same-package references in TaskDraft/tests. Preserve bodies and annotations verbatim.
- [x] Run layout tests then full fmt/verify using .local/model-packages-build. Verify protected snapshots, old imports and whitespace diff.
- [x] Independent read-only review against pre-task source; update architecture, project structure and verification docs.
- [x] Update shared handoff with verified outcome, keeping active decisions and the pending MCP verification code unchanged.
