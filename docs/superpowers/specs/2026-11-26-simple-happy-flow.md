# Happy-case ChatPay

> Tài liệu lịch sử của đợt triển khai. Không dùng các field/schema cũ bên dưới
> làm contract hiện hành; xem [team-contract](../../team-contract.md).

User-approved scope: transfer and phone topup, text/images, supplementation, form edits, history and basic retry. Remove amount suggestions, option selection, complex correction heuristics, local QR decoding and QR fallback.

POST returns `{chat_id,messages:[user,sami]}`. Open returns chat_id/messages/config. History keeps items/next_cursor/has_more. Messages have stable message_id, sequence, role, created_at, text, optional client_msg_id/attachment and a typed draft. Every Sami message carries current draft object or explicit null; latest Sami owns active draft, so no separate active_draft/blocks/phase is needed. Edit-only ACTION keeps draft_id/version/changes. Both draft views include task_type.

Flow: validate -> replay/start -> Azure understand -> verify one candidate per field or AI-owned image.qr_transfer -> banking lookup/catalog -> form completeness/eligibility -> text+draft -> save/replay. Images go directly to AI. Failure returns a short error while preserving the previous draft; no local image decoding or fallback. Upstream QR support was verified with three original fixture images and empty QR input; Azure returns image.qr_status and typed qr_transfer, which the previous DTO ignored.

Four DB tables remain because they own sessions, history, idempotency and current forms. Keep short transactions, ownership and attempt/version fences. No deletion of existing business rows or applied migration history. Retired workflow JSON is tolerated at the legacy-read boundary; new snapshots only persist business fields plus missing_fields/last question. Runtime image-failure counters are removed.

Directories keep explicit responsibilities: api/dto, application, ai/dto+transport, transfer, topup, persistence, demo banking adapters. No dynamic form engine, strategy factory or Map payload. Existing Azure/Ollama YAML selection remains.
