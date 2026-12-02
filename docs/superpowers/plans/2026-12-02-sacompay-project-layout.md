# SacomPay Project Layout Implementation Plan

**Goal:** Move the BE module to `sacompay-chat-service`, base package
`io.marketplace.services.chat`, organized by layers without business changes.

**Architecture:** OpenAPI delegates remain in `api/delegate`; business orchestration
and processors in `service`; HTTP integrations in `service/client`; JPA repositories
and entities separate. Forms/domain data live in `model`, AI and response mapping
in `mapper`, constants/exceptions/auth/filter concerns in `common`, helpers in `utils`.
Generated wire models remain generated. No artificial controller/consumer logic.

**Tech Stack:** Java 21, Spring Boot, OpenAPI generator, JPA, Liquibase, React.

- [x] Record existing migration content hashes and add layout regression checks.
- [x] Move module, classes, packages/imports and OpenAPI generation configuration.
- [x] Move Liquibase resource without changing historical content/logical identity;
      retain historical custom-change class names for checksum compatibility.
- [x] Update scripts, Docker/compose, IDE references and current documentation.
- [x] Build/test with isolated output/DB, validate existing DB migration identity,
      review layout and smoke test running service.

Directories `controller`, `consumer`, `specification` are documented extension points;
do not generate unused code. Keep `.local` credentials and existing user processes.
