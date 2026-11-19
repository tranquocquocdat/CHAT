# Liquibase migration and Swagger documentation

**Goal:** Adopt Liquibase as the user's migration standard and publish usable Swagger/OpenAPI with integration and database documentation.

**Design:** Keep existing SQL schemas and JPA behavior. Liquibase XML wraps the original H2/Oracle SQL payloads; no Flyway dependency or active configuration remains. Fresh DB creation and explicit adoption of recognizable legacy schemas are separate guarded paths. Local adoption defaults on for existing demo data; Oracle adoption defaults off and requires operator opt-in. Incomplete/unrecognized schemas halt. Never drop/recreate user data or remove legacy migration history.

Swagger uses a Spring Boot3.5-compatible springdoc2.8.x UI. Its OpenApiCustomizer loads the existing canonical Chat OpenAPI into the runtime document instead of inferring loose Map schemas. Package the canonical contract at Maven resource-copy time, with no manually maintained duplicate. Expose /v3/api-docs, /v3/api-docs.yaml and /swagger-ui/index.html; preserve bearer protection on the business routes.

- [x] Add regression coverage for Swagger schema/auth/paths and Liquibase fresh DB, repeat startup, legacy adoption, preservation and unsafe-schema rejection.
- [x] Replace Flyway runtime/config with Liquibase and guarded changelog over unchanged SQL.
- [x] Add Swagger UI/OpenAPI configuration and ensure executable JAR/Docker build include the contract.
- [x] Verify clean Java suite, database upgrade on a backup/copy first, packaged demo/mock flow and actual Swagger UI.
- [x] Write integration/migration docs, update live references/project instructions and complete read-only review. Commit only explicit task paths after final checks.

Review identified one future maintenance constraint: migrations renaming/dropping baseline objects must also update the schema guard. This is documented in the database guide. Both lowercase and default uppercase H2 repeat-startup paths are covered by regression tests.

**Limits:** Live Oracle/Redis and Docker daemon checks depend on infrastructure; report actual checks only. No AI API activation, real transfer or MFA. Preserve unrelated IDE/compiler/vcs/.vscode changes. Keep SQL payloads unchanged and use forward-only future changesets; no destructive rollback is provided for baseline adoption.
