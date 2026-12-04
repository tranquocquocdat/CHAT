# Clarify chat orchestration

**Goal:** Make the existing send -> AI -> task -> save flow easy to read without changing behavior, wire payloads, or DB rules.

**Design:** ChatService exposes validation/replay/start/process/finish stages. ConversationOrchestrator separates ACTION, AI failure, supported-intent processing and task replacement into named methods. UnderstandRequestMapper owns request/image/task-state construction; AiClient remains the model call boundary. Keep public constructors for existing tests and preserve the latest user edits that route directly on the AI intent without lexical overrides.

- [x] Pin request projection/privacy and phase/last-question priorities with focused tests.
- [x] Extract request mapping and flatten service/router stages without new strategy/engine abstractions.
- [x] Verify full Java suite, frontend and Node regressions; review against the working-tree baseline and update the flow guide.

**Constraints:** Validate before replay; check enabled after replay; do not move request-building exceptions into AI transport error handling. Keep ACTION local, one AI call for accepted non-ACTION turns, QR fallback, failed switch behavior, current draft preservation, cancellation rules, and attempt/version persistence untouched. Do not restart or stop user debug processes.

**Validation:** 172 Java tests passed with zero failures/errors and formatter passed. FE47 tests/build and Node13 tests passed. Four new mapper tests cover privacy, last-question/phase priority, QR metadata and propagation of mapping failures outside the transport catch. Independent review found no actionable regressions against the saved working-tree baseline.

**Ruling:** Full regression exposed a stale API expectation that a bare amount must be rejected lexically. The saved pre-refactor sources reproduced the exact same failure. Kept current intent-based production routing and changed the cancellation scenario to the stub's actual unknown intent, also asserting no cancelled task_state is sent. The existing router test continues to cover bare-amount intent routing. Baseline/refactored source snapshots and reproduction logs are in ignored .local files.
