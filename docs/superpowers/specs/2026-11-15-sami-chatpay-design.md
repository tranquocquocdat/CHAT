# SAMI ChatPay demo design

> Tài liệu lịch sử của đợt triển khai. Không dùng các field/schema cũ bên dưới
> làm contract hiện hành; xem [team-contract](../../team-contract.md).

Authority: `AGENTS.md` and the user's request to build the complete demo. The workspace initially contains only that file; there is no existing Git checkout, contract, parent POM or implementation. `SAMI_CHATPAY_CODEX.md` is referenced by the IDE but absent on disk.

The chosen stack is React + TypeScript, Java 21 + Spring Boot, Oracle for business records, Redis for per-chat leases, and a separate Node HTTP AI mock. This follows the user's supplied architecture. A test/local profile may use H2 Oracle compatibility mode and process-local leases so the demo can be verified without Docker; it must never be presented as Oracle verification. No real transfer or confirmation endpoint is implemented.

## Architecture and boundaries

`frontend/` contains the popup, optimistic messages, same-payload retry, block rendering and cursor history. `sacompay-chat-service/` owns identity, session lifecycle, two short JDBC transactions around remote AI, persistent replay, draft validation, local beneficiary resolution and real VietQR decoding. `ai-mock/` is an independent stateless HTTP fixture server. `contracts/` records chosen API schemas and AI fixtures. `compose.yaml` starts Oracle, Redis, AI mock, Java and React together. Production has no demo authentication or fixture adapters; startup without an explicitly selected demo or local profile fails closed.

Oracle records chats, messages with strictly increasing per-chat sequence, turns with unique (chat_id, client_msg_id), attempt token/deadline, replay JSON, current draft and immutable draft versions. Row locking fences turn acquisition and completion; remote calls happen after committing acquisition. Expired attempts can be taken over by the same ID/payload, and only the current attempt token can finalize. Redis uses SET NX PX with owner-safe Lua release; the database remains the final fencing authority. Closing a session invalidates in-flight completion.

Text candidates require source evidence and independently parsed amount. Beneficiaries and destination lookup stay in Chat; the AI receives minimal task state without customer ID, JWT, source account or contact list. VietQR is decoded from PNG/JPEG with ZXing and validates TLV, payment AID, transfer service, currency/country and CRC16. Temporary images are AES-GCM encrypted and deleted in finally, and stale temp artifacts are purged at startup. Metadata alone goes into history.

## Approaches

The requested Java/Oracle/Redis architecture is selected. An all-browser mock would not exercise Chat ownership or persistence. A full enterprise integration would require unavailable source and credentials; fixture adapters remain isolated to demo configuration. H2 is a supplementary verification profile, with distinct Oracle migrations and explicit documented infrastructure limits.

## Contract

The Confluence source audit in `docs/source-audit.md` supplies the AI wire format and official block field names. Chat endpoints use `/sami/v1`, `client_msg_id`, JSON/base64 image and stable IDs shared by POST and history. Text and notice blocks use `content`; action selection uses `{draft_id,version,option_ref}`. Phases are NEED_INFO, NEED_SELECTION, ENOUGH_INFO. History reads newest-first internally and returns chronological `items`, `next_cursor`, `has_more`.

## Verification

Cover two-turn same-draft updates, replay and changed-payload conflict, concurrent requests, expired attempt fencing, closed-session completion, owner isolation, action references, keyset pages with equal timestamps and concurrent inserts, invalid cursors, QR amount/no-amount/text/conflict/AI-failure, image cleanup, HTTP AI privacy and strict schema. Build frontend and backend, test the independent mock, then exercise the running local stack over HTTP. Oracle/Redis integration is required before claiming those services verified.
