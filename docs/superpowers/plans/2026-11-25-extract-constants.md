# Extract runtime constants

**Goal:** Replace hardcoded protocol values and business limits with named constants without changing transfer, topup, retry, history, or persistence behavior.

**Architecture:** Reuse existing state enums. Keep AI protocol constants, shared draft fields, and client protocol constants in focused classes. Keep operational settings in YAML. Move the existing Ollama prompt unchanged to a classpath resource. Fixtures, migration snapshots, and test examples remain literal data.

**Constraints:** Work on main as requested earlier; keep API values and DB schema unchanged. Keep independent literal expectations in tests to detect accidental wire changes.

- [x] Inventory recurring values in Java and React runtime code.
- [x] Extract protocol codes, field names, validation limits, and adapter paths; reuse existing enum values and Spring HTTP constants.
- [x] Extract Ollama prompt without changing its content.
- [x] Run Java tests/package, frontend tests/build, and runtime configuration checks; review diff for behavior changes.

**Review focus:** Intent routing, JSON subtype tags, image candidate origin, default limits, historical replay serialization, and Ollama prompt must retain the same values.

**Validation:** Maven clean verify: 161 tests, zero failures/errors, formatter check passed. React: 47 tests and production build passed. Node configuration/banking tests: 10 passed. Original runtime prompt and new resource compare byte-for-byte equal. No API/DB migration changes.

**Ruling:** This is a mechanical behavior-preserving refactor; reuse the existing regression suites and independent literal expectations instead of adding tests that merely assert constant definitions. Keep the user's main-only workspace preference. TypeScript literal unions inferred from constant arrays require readonly string[] when checking arbitrary remote status strings; this preserves the prior includes behavior.

**Review:** Independent review found no behavioral regressions. Restored the JPA table-name declaration instead of coupling it to a UI block constant. Added the existing persisted value CLOSED to DraftStatus so closing a draft does not depend on SessionState.
