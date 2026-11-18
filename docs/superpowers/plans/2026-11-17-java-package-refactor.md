# Java package refactor

> **For agentic workers:** Use superpowers:executing-plans; perform the mechanical move inline and request a final review. No Git metadata exists in this workspace.

**Goal:** Split Java source by responsibility without changing business rules, REST/AI JSON, fixture data, SQL, transaction boundaries or runtime configuration.

**Package map under `vn.sacompay.chat`:**

| Package | Classes/responsibility |
| --- | --- |
| root | ChatApplication and component-scan root |
| api | ChatController, DemoCatalogController, ApiErrors |
| application | ChatService turn orchestration |
| persistence | ChatRepository, unchanged SQL/transactions |
| coordination | SessionLease, unchanged local/Redis behavior |
| transfer | TransferProcessor, DraftActions, DraftPresenter, DraftPolicy, DraftChoices, Objections, CancellationIntent, AmountParser |
| ai | AiClient, UnderstandModel |
| config | AiModelConfiguration, ChatLocaleConfiguration |
| demo | Fixtures, SacompayCatalog, DemoCatalog |
| media | EncryptedImages, VietQrDecoder |
| message | ChatCopy |
| security | DemoSecurity |
| support | Json, ApiException, AccountIdentifier |

**Structural extractions:** Move the two top-level helper classes out of ChatController.java. Move validateAction/validateChanges bodies unchanged from ChatRepository into transfer.DraftActions, removing the transfer -> persistence dependency. Make only cross-package entry points accessible; keep transfer helpers and fixture implementation internal. Tests move to matching packages and retain all assertions. Existing classpath resource paths remain absolute and unchanged.

**Verification:** Save an ignored source/resource/contract snapshot before edits. Run the existing Java suite before and clean-verify after the move, ensuring stale .class files cannot hide scan collisions. Compare normalized class bodies and extracted validator bodies, and verify resource/contract hashes unchanged. Run HTTP draft, objection, catalog and browser smoke against the rebuilt local app. Check package dependencies for cycles and request read-only review. Update live source links and README package map.

- [x] Capture snapshot and verify baseline.
- [x] Move source/tests, extract helper classes and draft validation, update imports/accessibility.
- [x] Clean build, preserve all existing test assertions and inspect structural diff.
- [x] Verify packaged runtime, HTTP/browser smoke and immutable resource/contract hashes.
- [x] Complete code review and documentation.

**Completed verification:** Baseline and post-refactor `scripts/mvn.ps1 clean verify` each passed 70 tests in nine classes. The source audit matched 28 normalized class bodies, both relocated validators and all nine test bodies; main resources/contracts are byte-identical and package imports have no cycles. The clean JAR contains only ChatApplication in the root package. After restarting the packaged app with sacompay data and remote AI, remote-ai-smoke, objection-smoke and desktop/mobile browser-directory-smoke all passed. Read-only review reported no important findings. README includes the package map; docs/verification.md records the checks and limits.
