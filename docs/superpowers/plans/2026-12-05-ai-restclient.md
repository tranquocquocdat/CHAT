# AI RestClient Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace manual JDK HTTP request/response handling with Spring RestClient using the existing AI DTOs.

**Architecture:** Keep AiClient and AiHttpClient boundaries and their existing public methods. AiHttpClient uses one configured RestClient, sends UnderstandRequest directly and reads UnderstandResponse directly. Retain intent-specific field projection as a local JSON reader configuration, without changing shared DTOs or the application ObjectMapper.

**Tech Stack:** Java 21, Spring Boot 4.1.1, Spring Web 7.0.9, Jackson 3.1.5, JUnit.

**Spec:** User-approved direct RestClient design in this conversation; existing source and docs/typed-chat-flow.md define compatibility.

## Global Constraints

- Work on main; preserve existing uncommitted changes and running services/IntelliJ.
- Use an isolated build output under .local; do not change production DB or applied migrations.
- Keep OpenAPI, Mobile/AI JSON, DTOs, request IDs, error codes, orchestration and replay unchanged.
- Keep one outbound call; no runtime fallback, retry, provider switch or extra memory.
- Preserve strict typed parsing and ignore unsupported fields by intent before binding.
- Keep credentials private and timeout configurable.
- No new HTTP framework or generic client abstraction.

## Review Focus

- A slow response body after headers must still respect the configured deadline.
- Missing Content-Type must continue to accept valid JSON, as the current client does.
- Malformed/empty JSON and mismatched request IDs remain AI_OUTPUT_INVALID.
- HTTP errors and network failures retain their existing classifications.
- Numeric coercion and malformed fields from unrelated intents preserve current behavior.

## Task 1: Migrate the AI transport and verify compatibility

**Files:**
- Modify: sacompay-chat-service/src/main/java/io/marketplace/services/chat/client/ai/AiHttpClient.java
- Test: sacompay-chat-service/src/test/java/io/marketplace/services/chat/client/ai/AiClientTest.java
- Update: docs/typed-chat-flow.md, docs/service-build.md, docs/verification.md

**Interfaces:**
- Consumes UnderstandRequest from the existing UnderstandRequestMapper.
- Preserves AiHttpClient(Json, String, String, long) and understand(UnderstandRequest) -> UnderstandResponse.
- AiClient.Answer and all error codes stay unchanged for consumers.

- [x] Add a local HTTP test that sends response headers and a partial body promptly, then delays the remainder past the deadline; expect AI_TIMEOUT.
- [x] Run the test on the old client and record its actual result before implementation.
- [x] Configure RestClient with the existing connect timeout, configured read timeout, internal key, JSON converters and status mapping.
- [x] Send the request DTO and receive the response DTO; keep intent-specific JSON projection and strict mapper settings local to the client.
- [x] Pin request headers/UTF-8, status mapping and invalid-body behavior with real loopback HTTP tests where existing coverage is missing.
- [x] Run the AI/client/configuration tests, then mvn fmt:format verify using .local/ai-restclient-build.
- [x] Verify contract snapshots, inspect the final diff and update implementation/verification docs.
- [x] Obtain a read-only final review of this scoped change; address material findings and rerun affected checks.

Final verification: 238/238 BE tests, unchanged 122 contract snapshots, two live Azure text cases passed. Review fixes preserve escaped URI paths and status mapping before Content-Type parsing. Read timeout is explicitly per read, including response body reads; no aggregate request deadline is claimed.

No commit or restart is requested by this task.
