# OpenAPI-first Implementation Plan

User explicitly selected the Identity-style build: YAML -> generated Spring API/controller/delegate/models -> handwritten delegate implementation.

**Goal:** `mvn clean compile` generates and compiles real HTTP endpoints and request/response models from `src/main/resources/static/api.yaml`.

**Architecture:** OpenAPI Generator public Spring/Boot4/Jackson3 templates, no private template copy. Generated code under `${project.build.directory}/generated-sources/openapi/src/main/java`, packages `io.marketplace.services.chat.api` and `.model`. Handwritten delegates call current application services. Typed response conversion bridges internal persistence snapshots to generated wire models. A request-body advice preserves strict raw input/hash before generated-model binding. Swagger UI reads packaged `/api.yaml` as the authoritative spec.

**Constraints:** Main only. Preserve current unrelated edits, DB/migrations, two short transactions, payload hash, retry/history, transfer/topup/text/image behavior. No generated code edited or checked into src/main/java. Use isolated Maven output to avoid IDE compiler conflicts.

- [x] Add regression tests proving routes are generated controllers, generated models bind, raw hash/strict validation still apply and packaged YAML is available.
- [x] Define complete OpenAPI YAML schemas/routes and configure generator at generate-sources with delegatePattern, useSpringBoot4/useJackson3, ApiUtil support, no unnecessary custom templates.
- [x] Run generation; inspect generated controller/delegate/model APIs and compile from clean output.
- [x] Implement Chat/Demo delegates and typed response mapper; preserve raw request via advice. Remove handwritten route controllers and code-first DTO documentation annotations.
- [x] Serve YAML in Swagger; update snapshot export/build docs/Postman guidance without changing request URLs.
- [x] Run clean compile, full verify and isolated runnable-jar smoke. Validate generated source/classes/artifacts, endpoint ownership, input strictness, replay/history and both task schemas.

TemplateDirectory is deliberately omitted: the public generator templates are sufficient unless generation proves otherwise. This follows the user's instruction that templates are optional. Real bank/AI credentials remain outside source and artifact filtering.

## Verification and decisions

- Full isolated clean verify PASS155 tests; final Swagger verify PASS3 after UTF-8 resource-read correction. Real default-output clean compile also passed and generated20 models plus Chat/Demo API/controller/delegate/ApiUtil.
- Generated responses match internal JSON for greeting and pending/ready transfer/topup. Raw omitted-vs-null retry conflict and original415/413 image errors have HTTP regression tests.
- Final FE51 tests and production build passed. Chrome with real Azure and isolated Java/banking mock/Vite passed transfer and topup at375/1440, including transfer edit to600000, no transfer form in chat, automatic handoff, local confirmation and reopen. Temporary processes were stopped.
- Raw source JSON passed9 JSON Schema wire-shape cases. Removed OpenAPI Generator JSON export because its documentation generator targets3.0 and changes3.1 null/type unions. The optional Node exporter instead parses source YAML directly using frontend dev-only yaml dependency. The Java code-generation execution remains standard and unchanged.
- Applied Liquibase files unchanged; current user IDE processes and unrelated edits preserved. No actual money execution.
