# Local Image Storage Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Save original chat image files locally before sending the unchanged IMAGE request to Azure AI.

**Architecture:** ChatService calls an ImageStorageClient after start/replay and before the orchestrator, outside database transactions. LocalImageStorageClient writes atomically within a configurable root; MessageValidator returns the bytes already inspected.

**Tech Stack:** Java 21, Spring Boot, JPA/Liquibase, Java NIO, existing generated OpenAPI models and JUnit/MockMvc.

**Spec:** docs/superpowers/specs/2026-12-05-local-image-storage-design.md

## Global Constraints

- Work on main; preserve earlier dirty/staged changes; no commit or service restart requested.
- Preserve OpenAPI/AI/Mobile/Postman contracts and applied migrations.
- No QR processing, cloud upload SDK, new database table or download endpoint.
- Store under `.local/uploads` by default, configurable with IMAGE_STORAGE_DIRECTORY.
- Build/test only in `.local/image-storage-build`; use temporary image directories in tests.

## Review Focus

- Different sessions reusing a client UUID must not overwrite each other's images.
- Invalid or unauthorized requests must not create files or call AI.
- Disk errors preserve the current draft and produce a stable replayable error turn.
- Completed retries must preserve file and response, without another AI call.
- Byte preservation and containment: JPEG/PNG files must match the upload and stay under root.

### Task 1: Store accepted images outside DB transactions

**Files:**
- Create: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/client/storage/ImageStorageClient.java`
- Create: `sacompay-chat-service/src/main/java/io/marketplace/services/chat/client/storage/LocalImageStorageClient.java`
- Modify: `service/ChatService.java`, `service/validation/MessageValidator.java`, `config/ClientConfiguration.java`, `src/main/resources/application.yml`
- Test: `src/test/java/io/marketplace/services/chat/feature/transfer/ChatApiTest.java`, `src/test/java/io/marketplace/services/chat/client/storage/LocalImageStorageClientTest.java`

**Interfaces:**
- Produces: `ImageStorageClient.store(String chatId, String messageId, String mediaType, byte[] contents)` returns void; IO failures are UncheckedIOException.
- Changes: `MessageValidator.validateImage(MessageRequest)` returns inspected bytes, null for TEXT.
- Consumes: generated MessageRequest; ChatRepository.start/replay/finish unchanged.

- [x] Extend the existing real HTTP IMAGE test to require a file matching original bytes, unchanged AI Base64/text, replay, metadata-only DB and one AI call. Add foreign/invalid request and disk-failure coverage using a temporary directory.
- [x] Run targeted ChatApiTest IMAGE test; expect failure because the uploaded file does not exist yet.
- [x] Add storage-client filesystem tests: PNG/JPEG, same ID in two chats, invalid IDs/path escape, repeat write, no leftover temporary file.
- [x] Implement the typed client, atomic local adapter, bean/YAML setting and ChatService integration; reuse inspected bytes.
- [x] Run focused storage/API tests and compare actual results to the behaviors above.

### Task 2: Verify and document the source change

**Files:** `docs/local-image-storage.md`, `docs/typed-chat-flow.md`, `docs/project-structure.md`, `docs/verification.md`, `AGENTS.md`, ignored shared-context/handoff.md.

**Interfaces:** Consumes Task 1; no additional product behavior.

- [x] Document path/config, flow, error/retry behavior and that image download/history rendering is not added.
- [x] Run formatter and full Maven verify with the isolated output; expect BUILD SUCCESS, zero failed tests.
- [x] Check project layout, protected contract hashes and git diff --check.
- [x] Request one fresh read-only review of this change, resolve material findings and record evidence. Windows junction regression RED→GREEN; final fmt/verify 299 tests passed.
- [x] Update plan/ledger/handoff. Leave MCP paused and do not commit/restart services.
