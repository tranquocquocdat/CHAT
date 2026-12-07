# Feature Components Implementation Plan

> Use superpowers:executing-plans for this task.

**Goal:** Extract three focused components without changing behavior or contracts.

**Approved design:** User approved the preceding design discussion: flat feature packages; TransferDraftUpdater owns the existing applyAi body, TransferReplyComposer and TopupReplyComposer own existing question bodies. Processors retain business lookups, policy, status and progress. AiResponseMapper remains pure mapping. Topup's short AI application remains inline. No common interface or registry.

**Constraints:** Main, preserve existing dirty work. No commit/restart, IDE output changes, API/AI/DB changes or migration edits. Use Lombok RequiredArgsConstructor for Spring beans. All direct processor construction in tests must supply real components through test utilities, not production compatibility constructors.

## Task 1: Extract components

- [x] Run existing transfer/topup processor tests as characterization baseline.
- [x] Move applyAi verbatim into TransferDraftUpdater.applyAi(TransferDraftState, MessageRequest, UnderstandResponse).
- [x] Move question bodies verbatim into TransferReplyComposer.question(List<String>, TransferDraftState) and TopupReplyComposer.question(List<String>), each injecting MessageService.
- [x] Inject components into processors; update test composition in TestServices and existing call sites. Keep policy precedence and all workflow decisions unchanged.
- [x] Full fmt/verify in .local/feature-components-build, snapshot check, diff check and independent review. Existing tests cover QR priority, bank matching, ambiguity, partial updates, form edits, missing fields, localization, policy precedence, history/replay and Spring wiring. Final verify: 287 tests, 0 failures/errors/skips, BUILD SUCCESS, exit 0. Review clean; 122 protected snapshots unchanged.
- [x] Update feature architecture, project structure, typed flow and verification documentation.
