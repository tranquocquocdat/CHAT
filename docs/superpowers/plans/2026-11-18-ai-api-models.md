# AI API model inventory

**Goal:** List every documented Chat-to-AI API and provide request/response records for missing endpoints without extending the running draft demo.

**Authority:** AI specification page2500624558 v6, sections6/7 and history.turns; existing local OpenAPI covers only understand. Current UnderstandModel is already implemented. Answer and summarize models are documentation-based DTOs, not verified remote clients or additions to the mock server.

- [x] Inspect existing call sites, local OpenAPI and stored current-day Confluence content.
- [x] Add answer/summarize request/response records, metadata and common error envelope, with Lombok builders for requests.
- [x] Verify JSON property names, optional-field omission, history shapes, response extensions and exact metadata numbers; run clean Java verification.
- [x] Document all endpoint/model/field mappings and active-versus-prepared status, review and commit only this task's paths.

Preserve understand transport, validation, DTOs and transfer behavior. New DTOs do not enforce the full upstream business validation or enable FAQ/handoff. Remote answer/summarize schemas are not published in this workspace, and these clients will need contract checks before activation.

**Verification:** clean Maven verify passed79 tests with0 failures/errors/skips,56 format-compliant Java files and executable JAR. Three new contract-shape tests cover optional omission, separate answer/history and summarize/turn shapes, extension tolerance, error envelope and exact cost parsing. Independent read-only review found no actionable issue. No frontend/mock source or active AI transport changed; no remote answer/summarize call was made. Preserve unrelated IDE/compiler/vcs and .vscode state when committing explicit task paths.
