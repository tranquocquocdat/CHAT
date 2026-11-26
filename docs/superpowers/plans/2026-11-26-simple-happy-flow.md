# Implement simple happy-case flow

Spec: ../specs/2026-11-26-simple-happy-flow.md

- [x] Replace block responses with messages/text/typed draft and migrate FE/Postman/OpenAPI together.
- [x] Route images directly to AI, bind observed QR extension and remove local decoder/fallback.
- [x] Reduce transfer/topup processors to verified inputs, banking enrichment, form checks and plain text.
- [x] Remove obsolete workflow fields/helpers, selection/suggestions and image lockout; preserve history/retry and legacy read conversion.
- [x] Update focused tests, run Java/FE/Node verification and live Azure text/image happy cases.
- [x] Update active documentation and instructions to the new accepted scope.

Work is performed in the main-only workspace preference. Independent agents own persistence/API, frontend, and contracts/Postman; root owns AI/application/domain and integration. Preserve unrelated current uncommitted work and credential files. Applied DB migrations and old business data are not discarded.
