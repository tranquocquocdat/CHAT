# Trusted upstream cleanup

Approved scope: simplify Chat BE for SacomPay integration. Remove handwritten runtime Java comments (excluding applied Java migrations/generated code), repeated upstream schema/type checks and duplicate upstream limits guards. Keep typed mapping, HTTP/JSON failures, request correlation, ownership, Mobile validation, idempotency/version and business eligibility.

- Replace custom AI tree filtering/coercion module with direct typed JSON binding; no response Bean Validation or repeated intent allow-list check.
- Use existing ErrorCode constants for scattered HTTP statuses. Protocol identifiers, regexes, message keys and defaults remain named contract/configuration values; do not replace literal text inside SQL/annotations blindly.
- Strip comments with a lexical scanner preserving Java strings, chars, text blocks and line breaks; applied migrations remain unchanged.
- Update tests for trusted schema semantics. Run clean verify, layout/error catalog checks and review the diff. No DB/Mobile wire contract change; no production-readiness claim until private core clients/JWT/Oracle are tested in the target environment.

Verification: focused test first failed on the old schema guard; direct converter focused test passed. Final Maven verify: 314 tests, 0 failures/errors/skips, format passed. Node layout/error catalog checks: 8/8. Read-only independent review found no blocking regression or accidental string/SQL edits; scalar binding coverage added per review. No applied migration/generated source/Mobile OpenAPI changes. Integration against private SacomPay clients/Oracle remains environment work.
