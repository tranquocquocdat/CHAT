# Public Service Build Alignment Plan

User authorized public replacements for unavailable internal Sacombank components.

**Goal:** Match the sample service build structure using public dependencies, with generated OpenAPI from controllers/DTOs and explicit API metadata.

**Architecture:** Spring Boot 4.1.1 BOM manages the platform. Spring AI 2.0.x and springdoc 3.1.x replace the previous Boot 3 stack. Jackson 3 is used consistently, retaining Jackson annotations as required by that library. No private starter, invented repository or unused Kafka/Netty/mapper dependencies. Business contracts, persistence migrations and Java package names stay stable.

**Execution:** Apply writing-plans/executing-plans inline. Main only. Preserve unrelated user changes. Test on isolated DB/ports; do not stop IntelliJ.

- [x] Add failing Swagger checks for API metadata, generated schemas, real inbound body, polymorphic drafts and grouped docs.
- [x] Align POM coordinates/name/packaging, metadata and build plugin properties; select compatible public dependencies, resource-filter API metadata only.
- [x] Migrate Jackson/Boot test API usages to the public Boot 4 stack; preserve strict input validation, payload hashing and legacy stored JSON reads.
- [x] Replace JSON-contract copying customizer with metadata/security/group configuration. Annotate HTTP controllers and exceptional wire schemas explicitly; do not change runtime payloads.
- [x] Clean build and run all BE tests, format and full verify. Check Swagger UI, JSON/YAML/grouped docs and existing banking wiring on an isolated app.
- [x] Update docs with exact public substitutions, build/run commands and verified limitations.

No production Sacombank security integration is implied. Demo auth and current endpoint behavior remain in scope. Public Maven Central confirmed Boot4.1.1, Spring AI2.0.x and springdoc3.1.x artifacts are available. Dependency versions copied from the sample are omitted when the Boot BOM already manages them.

## Verification

- Full isolated Maven verify PASS:149 tests (`.local/public-build-final-verify.log`). Final image-error documentation update: targeted Swagger verify PASS3 tests (`.local/public-build-release-verify.log`).
- Executable and source jars built and copied to normal target artifact paths.
- Standalone Boot4.1.1 application: Swagger UI/JSON/YAML/group/export, create/history/close chat, independent BankInfo/Bene keys and three customer catalogs PASS. Temporary app/mock processes stopped.
- Ajv2020 validates final exported spec against9 positive/negative greeting/draft cases; no runtime dependency added. Nullable refs/unions and inheritance issue found in review was fixed and re-reviewed.
- Environment placeholders remain unfiltered in YAML, secret scan358 files PASS and git diff --check PASS. Oracle and real Azure inference were not re-tested by this build smoke; existing Java HTTP adapter tests cover request/response behavior.
