# Document review and source readability implementation plan

> **For agentic workers:** Use superpowers:executing-plans for inline implementation and request one final read-only review. The user authorized document alignment, formatting, local Git initialization and commits.

**Goal:** Recheck the published ChatPay requirements, finish the authorized transfer-draft flow, make the existing source readable and commit a verified local repository.

**Architecture:** Keep the existing React, Java 21/Spring Boot, Spring AI HTTP adapter and package boundaries. Formatting is mechanical and checked independently from any demonstrated behavior fix. The previously agreed milestone ends at a reviewable draft; a pending scope question allows the user to request mock confirmation/MFA/results.

**Tech stack:** Java 21, Maven, React/TypeScript, Node 22, local H2/lease, configurable remote AI or HTTP AI mock.

**Spec:** AGENTS.md, the user's current request, docs/source-audit.md and current Confluence SRS v4 / FE v3 / Mapping v16 / AI v6 / one-turn v6 / SAS v8.

## Constraints and review focus

- Preserve API shapes, resources, fixtures, SQL and transaction boundaries during formatting.
- Keep current package boundaries; do not redesign working services.
- Preserve leading-zero/virtual accounts, question order, current-draft action fencing, retry/replay and same-session history.
- Check text, QR, missing fields, invalid lookup, correction, ambiguous beneficiaries and policy outcomes through the existing tests and runtime scripts.
- Do not add transfer execution or MFA to the previously agreed milestone without a clear scope change from the user.
- Commit only source, contracts, fixtures and documentation; keep local secrets, data, build output and tool caches ignored.

## Tasks

- [x] Read AGENTS/source and fetch current SRS, FE, Mapping, AI, one-turn, SAS and API-list versions. They match the last reviewed versions.
- [x] Capture a before-format snapshot and verify the current Java baseline.
- [x] Configure pinned, repeatable formatting; format Java and the existing frontend/mock/script source, keeping behavior unchanged.
- [x] Compare formatting against source fingerprints; investigate and regression-test any real flow defect found during the document audit.
- [x] Run clean Java verification, frontend/mock checks and draft/correction/browser smoke using the rebuilt application.
- [x] Update source audit, README and verification evidence; obtain final read-only review.
- [x] Initialize Git on main, inspect staged content and excluded private files, commit and verify a clean working tree.

## Execution record

- Current document versions: SRS 4 (2026-11-01), FE 3 (2026-11-02), Mapping 16 (2026-11-10), AI 6 and one-turn 6 (2026-11-11), SAS 8 (2026-11-06), API list 3 (2026-11-02).
- At the start Git was not initialized; existing global author name and email were configured. No identity was invented or changed.
- Baseline: Java70 and frontend40 passed. Final: Java70, mock15, frontend40/build and both style checks passed.
- Formatting audit passed for40 Java files,26 JavaScript/TypeScript runtime ASTs,2 normalized CSS files and8 resource hashes; POM differs only by formatting/plugin. No demonstrated requirement-driven behavior defect was found, so no business-code change or new implementation-mirroring test was added.
- Packaged legacy mock smoke passed13 groups; remote-AI draft and objection smoke passed; browser chat8 cases and directory2 cases passed. Latest runtime uses sacompay data and remote AI.
- Git initialized on main;162 staged files passed the known-secret/JWT/private-key check, with0 ignored private/artifact paths tracked. Git whitespace check passed. All24 contract files match the previous snapshot by SHA-256.
- Final fresh read-only review found no actionable issue and independently confirmed Java tokens/resources unchanged. The reviewer left upstream documents/older contract snapshot checks to the primary agent, which performed those checks; live Oracle/Redis and production deployment remain outside the claims. Finish with the authorized initial local commit.
