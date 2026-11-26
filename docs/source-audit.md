# Source audit for the ChatPay demo

> Historical source audit, retained as evidence of earlier implementations. Its
> blocks, selection, correction, local QR and infrastructure descriptions do not
> define the current demo. See [the current typed flow](typed-chat-flow.md) and
> [API/database design](chatpay-api-db-design.md) for the scope agreed on 26/11/2026.

## Recheck 2026-11-18: published documents and source readability

Fetched the current pages through the connected Confluence API. The core requirement versions are unchanged from the previous review:

| Source | Current version / last update (UTC) |
| --- | --- |
| [SRS](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2122383948) | v4 / 2026-11-01 08:11 |
| [SRS FE](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2480898317) | v3 / 2026-11-02 08:36 |
| [Mapping](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500788329) | v16 / 2026-11-10 07:26 |
| [AI specification](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624558) | v6 / 2026-11-11 01:02 |
| [One-turn processing](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2517860397) | v6 / 2026-11-11 08:02 |
| [SAS](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624528) | v8 / 2026-11-06 09:04 |
| [API list](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2122383966) | v3 / 2026-11-02 06:06 |
| [Send-message API](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2483650729) | v4 / 2026-11-02 06:58 |
| [App–Chat–AI integration](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2494103553) | v4 / 2026-11-02 08:02 |

The old API-Chat-03 link (page2483650753) returned 404 through the connector. SRS and the integration page still describe confirmation, Fund Transfer, MFA and event-driven results, while the agreed demo milestone ends at the reviewable draft. No new executable transfer contract is inferred from the unavailable page. Remote AI remains an explicit user-authorized option; the default local path still supports the separate HTTP mock.

Rechecked the implemented draft flow: open/send; bank -> account -> amount questions; official recipient lookup; duplicate choices; verified corrections/objections and form edits; fake limits/balance/risk; cancellation; QR/error fallback; replay and cursor history. Existing demo differences below remain explicit, including JSON naming, media support and conflicting policy values. No additional requirement-driven business change was identified in this pass.

The readability change formats Java, React/TypeScript/CSS, AI mock and development scripts, with pinned formatters and editor settings. Package boundaries and business behavior are preserved; verification evidence is recorded in [verification.md](verification.md#document-recheck-and-source-formatting--2026-11-18).

## Update 2026-11-16: SRS draft scope and Spring AI

The user selected SRS alignment through the reviewable draft, AI mock fixes and Spring AI. Published sources re-read: Mapping v16, one-turn v6, AI v6, SRS v4, SRS FE v3. The audit below records upstream content; current demo wire authority is contracts/*.openapi.json.

AI supported shapes now match source: history.text, secondary objects, safety.location and state-only task.fields. Spring AI 1.1.5 Generic Model wraps /understand with typed DTOs and known-field/type checks. First-turn 500k and whole-token 1tr2/12tr5/2 củ work. Image evidence requires a current image/status OK; image ERROR/TIMEOUT without QR stops mutation. Other/none preserves data; cancel requires current text evidence.

SRS form edits use EDIT_DRAFT without AI; CHAT/NEED_EDIT and K1–K5 use fake policy fixtures. Latest active_draft markers prevent historical actions after closure. Text is limited to 500; image defaults to 2 MiB PNG/JPEG. General OCR remains unsupported: one synthetic PNG has deterministic mock OCR by hash.

Deliberate differences: same-session cursor history, snake_case/blocks, nested draft, HTTP 201 and flexible client IDs preserve existing clients (older API used 200/UUID v4). PNG/JPEG is a decoder limitation. Minimum demo amount uses later-flow 2,000 VND, configurable; Mapping's 1,000 remains a conflict. SRS FE 2 MB vs SRS main 3 MB is resolved to 2 MiB. Real transfer/MFA remains excluded.

Technical image errors follow Mapping §6: HTTP 400/401/422 -> TB-94; 413 -> TB-07; 429/503/504/transport timeout -> TB-12. Valid VietQR remains usable per AGENTS. The sources still disagree; this is an explicit demo policy.

## Original source audit — 2026-11-15

Read on 2026-11-15 through the connected Atlassian tool. The repository initially contained only `AGENTS.md`; no existing OpenAPI or migration was available to override these demo choices.

## Sources checked

| Source | Read version |
| --- | --- |
| [AI API specification](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500624558) | v6, updated 2026-11-11 01:02 UTC |
| [App–Chat–AI mapping](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500788329) | v16, updated 2026-11-10 07:26 UTC |
| [Processing one chat turn](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2517860397) | v6, updated 2026-11-11 08:02 UTC |
| [App–Chat–AI integration](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2494103553) | Read successfully |
| [API list](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2122383966), [open session](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2484535465), [send message](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2483650729), [close session](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2484535659) | Read successfully; old message examples conflict with newer Mapping |
| [Database reference](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2487681027), [error codes](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2484535456) | Read successfully; incomplete legacy reference |

The referenced generated `contracts/ai-service.openapi.json` (OpenAPI 3.1, version 0.2.0) and original `contracts/fixtures/understand/` were not present in this checkout. The demo contract is locally authored from the readable documents; it is not claimed to be the generated upstream schema.

## AI HTTP contract

`POST /internal/ai/v1/understand`, `Content-Type: application/json`.

Required header: `X-Internal-Key`, shared via `AI_INTERNAL_KEY`. Recommended `X-Request-Id` equals body `request_id`. `GET /healthz` is unauthenticated. The documentation specifies 15 seconds AI total budget, 17 seconds Chat HTTP timeout and at least 20 seconds gateway timeout; demo timeouts should be configurable.

Required root request fields are `request_id: string`, `turn_id: string`, `intents_enabled: string[]` (nonempty) and `message: object`. At least one of nonblank `message.text` or nonnull `message.image` is required. Request unknown fields are rejected at **every level**; types must not be coerced. `schema_version` may be omitted and defaults to integer `1`; only `1` is allowed. `language` may be omitted or null; otherwise it is `vi` or `en`.

Canonical intent strings: `transfer.domestic`, `faq.answer`, `account.inquiry`, `handoff.agent`, `unknown`. A demo limited to transfer may enable `["transfer.domestic", "unknown"]`. Returned intent must be one enabled by that request. Do not use bare `transfer`.

Minimal first-turn request (no active draft):

```json
{
  "schema_version": 1,
  "request_id": "req_demo_1",
  "turn_id": "turn_demo_1",
  "language": "vi",
  "intents_enabled": ["transfer.domestic", "unknown"],
  "message": { "text": "Chuyển mẹ tiền chợ", "image": null },
  "task_state": null,
  "history": { "summary": null, "turns": [] }
}
```

Omitting `task_state` also defaults to null. Omitting `history` defaults to `{ "summary": null, "turns": [] }`. Omitting `customer_context` is valid. Do not send JWT, owner/customer ID, source account number, beneficiary records or transfer history.

Minimal later-turn task state, sufficient for the dependent `500k` fixture:

```json
{
  "task_type": "transfer.domestic",
  "draft_version": 1,
  "status": "PENDING_INPUT",
  "phase": "NEED_INFORMATION",
  "missing": ["amount"],
  "last_question": {
    "asked_fields": ["amount"],
    "text": "Bạn muốn chuyển bao nhiêu?",
    "options": []
  }
}
```

`task_type`, `draft_version` (integer >= 1), `status` and `phase` are the required properties **when** `task_state` is present. `fields`, `missing`, `last_question`, `rejected_candidates` and `image_descriptions` are optional. This minimal form intentionally omits all source account and recipient values. `status` allows `PENDING_INPUT` / `PENDING_CONFIRM`; task phase allows `NEED_BENEFICIARY`, `NEED_INFORMATION`, `NEED_SOURCE_ACCOUNT`, `NEED_CONFIRMATION`. These are different from UI phases.

If fields are later needed, documented keys are `bank`, `account_no`, `recipient_name`, `amount`, `reference`, `source_account`. Normal field shape is `{ "value": string|integer|null, "source": string|null, "state": string }`; only amount has integer value. Bank additionally permits `bank_code`. State may be sent alone. Source account has a different legacy shape and should be **omitted** in this demo. `account_ref` and `beneficiary_ref` are not normal task field properties. For saved beneficiaries, the spec explicitly says to send only `state`, without bank/account/name values.

`last_question.options` is for nonbeneficiary choices: `{ "index": 1, "label": "MB", "ref": "MBB" }`, all three required. Keep beneficiary selection local. `rejected_candidates` contains only verified values withheld due to ambiguity: `{ "field": "amount", "value": 500000, "reason": "MULTIPLE_CANDIDATES" }`.

For an image, send only the current turn's image:

```json
{
  "image_id": "img_demo_1",
  "media_type": "image/png",
  "data_base64": "...",
  "qr": [
    {
      "kind": "VIETQR_TRANSFER",
      "crc_valid": true,
      "index": 1,
      "static": false,
      "account_type": "account",
      "parsed": {
        "bank_bin": "970436",
        "bank_name": "Vietcombank",
        "account_no": "0601000888999",
        "amount": 500000
      }
    }
  ]
}
```

`image_id`, `media_type`, `data_base64` are required for an image; `qr` defaults to `[]` and should always be supplied after Chat attempts decoding. Media types: `image/jpeg`, `image/png`, `image/webp`. Each QR requires `kind` and `crc_valid`; other properties are optional. QR kinds: `VIETQR_TRANSFER`, `EMVCO_OTHER`, `GENERIC`; account type: `account` / `card`. Parsed optional keys: `bank_bin`, `bank_name`, `account_no`, integer `amount`, `reference`, `name`. AI must not reissue QR fields as text/OCR candidates; Chat already has them.

## AI response and validation

Always present in HTTP 200: `schema_version: 1`, matching `request_id`, `intent`, `relation`, `change_type`, `language`, `meta` with `prompt_version`. Other defaults: `fields: {}`, `secondary: []`, `needs: []`, `safety: { "prompt_attack": false }`, `reason: ""`. `image`, `option_choice`, `source_account`, `amount_ref`, `objection`, `faq_query`, `debug` may be null or absent. Java response readers ignore unknown properties for forward compatibility.

```json
{
  "schema_version": 1,
  "request_id": "req_demo_2",
  "intent": "transfer.domestic",
  "relation": "continue",
  "change_type": "fill",
  "language": "vi",
  "fields": {
    "amount": [{ "value": 500000, "evidence": "500k", "from": "text" }]
  },
  "secondary": [],
  "needs": [],
  "safety": { "prompt_attack": false },
  "reason": "",
  "meta": { "prompt_version": "understand.demo.v1" }
}
```

Enums and candidate rules:

- `relation`: `new`, `continue`, `other`.
- `change_type`: `fill`, `correction`, `new_recipient`, `cancel`, `none`.
- `fields` allowed keys: `bank`, `account_no`, `amount`, `reference`, `recipient_name_on_image`.
- Every candidate requires `value`, `evidence`, `from`. `from` is `text` / `image`; amount value is a positive JSON integer in VND; all other candidate values are strings. Account number remains a string to retain initial zeroes.
- Text evidence must occur literally in the current message. Image evidence must occur in the permitted image description after stripping lines beginning `[QR` (allow leading whitespace). Independently parse and compare amount evidence and resolve bank evidence. Never trust recipient name from AI as the official name; it comes from account lookup.
- `recipient_name_on_image` is only for a warning against the lookup name.
- `image.status`: `OK`, `TIMEOUT`, `ERROR`, `NOT_A_DOCUMENT`; `description` is string or null. No new image means response `image` is null or omitted.
- Prompt attack in text stops the turn; prompt attack in image excludes image evidence from this and subsequent turns. AI phase, customer response text and draft status are not authoritative outputs of `/understand`.

Technical error body: `{ "error": { "code": "AI_TIMEOUT", "message": "...", "retryable": true, "request_id": "req_demo_1" } }`.

| HTTP | Code | Retryable |
| --- | --- | --- |
| 400 | `AI_BAD_REQUEST` | false |
| 401 | `AI_UNAUTHORIZED` | false |
| 413 | `AI_IMAGE_TOO_LARGE` | false |
| 422 | `AI_OUTPUT_INVALID` | false |
| 429 | `AI_RATE_LIMITED` | true |
| 503 | `AI_UNAVAILABLE` | true |
| 504 | `AI_TIMEOUT` | true |

## Chat wire decisions and documented conflicts

The newer Mapping and turn document use `/sami/v1`, `client_msg_id`, request `type: TEXT|IMAGE|ACTION`, image `{media_type,data_base64}`, and response `{chat_id,turn_id,phase,draft_status,blocks,quick_replies}`. Older API pages use camelCase `clientMessageId`, a `data` wrapper and `draft`/`content` instead of blocks. Mapping itself has a table typo using `client_message_id`. With no repository contract, the AGENTS demo choice of snake_case and blocks is appropriate; publish it as a demo contract and document this divergence.

Text block: `{ "type": "text", "tb_code": "TB-08", "content": "..." }`. Notice adds `level` (`info` / `warning`). Transfer block documented primary keys: `draft_id`, integer `version`, `source_account: {ref,display}`, `target_bank`, string `target_account`, `beneficiary_name`, nullable integer `amount`, `amount_formatted`, `transfer_content`, `field_states`, `sources`, `action_button`. The target bank code spelling is inconsistent in the source example; define a consistent demo spelling. Always return the transfer block on transfer turns, including incomplete drafts.

`SELECT_OPTION` action payload uses `{ draft_id, version, option_ref }` in Mapping. Validate against the current session, draft, version and options. Source `CONFIRM_DRAFT` executes a real transfer and is outside the authorized demo; the demo stops at a reviewable draft.

UI phase mapping: missing bank/account -> `NEED_INFO`; missing amount -> `NEED_INFO`; ambiguity -> `NEED_SELECTION`; complete reviewable draft -> `ENOUGH_INFO`. Draft status is respectively `PENDING_INPUT` / `PENDING_CONFIRM`. AI task phases remain the distinct values above. Ask bank, then account number, then amount. Resolve a unique local beneficiary before asking these questions.

Explicit source disagreements resolved by AGENTS:

- AI spec section 8.17 says image `TIMEOUT`/`ERROR` fails the whole turn even with valid QR. Mapping case C02 and the later turn document permit verified VietQR fallback. Follow AGENTS and preserve valid QR fallback.
- Mapping counts candidates before verification; the later turn flow describes verification before counting. Keep ambiguous differing values unset; offer only verified choices as AGENTS directs.
- App integration says not to expose `GET .../messages`; AGENTS expressly adds same-session history for this demo. Implement Oracle keyset history as a deliberate demo addition.
- Older close API lists HTTP 200 and contradictory ACTIVE response fields; App integration specifies HTTP 204 without a body (404 is ignored by the App). Prefer 204 for the demo or document a deliberate response difference.
- AI request example includes full source account number, contrary to the same spec's no-source-account-number principle and AGENTS. Omit `task_state.fields.source_account` entirely.
- AI spec example 8.5 sends beneficiary options, while section 3.4 says beneficiary choices stay local. Keep them local in this demo.
- The legacy DB page has misaligned transaction column types and omits turn ownership/replay/cursors. Use a new migration designed for AGENTS requirements, not that table verbatim. Existing error-code page mostly covers unrelated wallet/invoice cases; demo Chat errors need explicit documented codes.
