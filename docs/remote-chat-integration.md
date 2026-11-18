# Remote Chat Service integration

The user supplied the Azure Chat Service URL and authorized testing the provided message request. This is a Chat API, not an AI /understand endpoint. Keep the existing Java/local API and add a separate React adapter.

Verified against the deployed service on 2026-11-16:

- POST `/sami/v1/chats` with `{language:vi}` -> 200, chat_id,feature_enabled,resumed,greeting_message.
- POST messages uses client_message_id, lowercase type text. The supplied `6000d` request returned 200 with amount6000, PENDING_INPUT/NEED_BENEFICIARY and a request for bank/account.
- Replies use user_message,message,drafts; roles user/assistant; text/notice blocks use text. Transfer fields are nested state/source/value objects. Stable server message IDs allow retry/history deduplication.
- GET messages returns messages/drafts, optionally after. It does not expose the local before/limit keyset contract. Adapt by retrieving the server list and presenting local pages keyed by message ID; do not describe this as remote keyset pagination.
- Published OpenAPI has no DELETE chat. Close the local popup without inventing a remote endpoint; the remote session follows its server expiry policy.
- The related deployed web client shows action envelopes `{client_message_id,type:action,action:save|select_option,draft_id,draft_version,fields?|option_id?,language}`. Image upload is multipart with JSON `message` and binary `image` parts. Only draft save/option selection are enabled; no confirmation/payment action is mapped.
- User-supplied quick reply POST was verified200: `{client_message_id,type:quick_reply,quick_reply_id:qr:transfer_text,text,language}`. It returned guide text asking bank/account/amount and no draft. Greeting quick_replies now render native buttons for transfer_text/transfer_image; handoff stays disabled. Internal QUICK_REPLY is remote-only; local API rejects it before HTTP. Payload and client ID remain unchanged on retry.

Implementation: Vite proxy `/remote-chat` -> the configured HTTPS service; authorization/passcode/device supplied server-side via non-VITE environment variables. Browser bundle receives only the profile name. Private configuration lives only in ignored frontend/.env.development.local and is never copied to examples/tests/public assets. Fresh JWTs live in the proxy's memory. Local API remains the default when no remote profile is selected.

## Demo authentication follow-up

The user supplied GET `/demo/v1/access`; direct verification returned 204, empty body, no authorization header or cookie. The deployed public web SDK calls this only to check the passcode. Its login method then calls `POST https://sacompay-mock.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io/mock/identity/v1/token` with `{customer_id:"demo-001"}` and no passcode/old JWT. Direct verification returned 200 with access_token/expires_in3600.

`frontend/remote-auth.ts` now mirrors that legitimate demo login on the development server: access check with passcode to Chat only; identity receives only fake customer ID; cache token in memory, renew 30 seconds before expiry, single-flight concurrent logins. Static JWT is optional. No JWT signing, no automatic replay of business POSTs, and no provider key in browser code. Current private development config enables this verified demo identity URL and customer. Production identity integration is not claimed.

Adapter normalizes field shapes, phases, notices, source display, active-draft state and errors for the existing UI. It preserves original client IDs and payloads on retries. Remote banks/sources not supplied by this API are not replaced with local fixture lists. Support manual bank code entry for remote form edits; no fabricated balance is displayed.

Validation: unit tests for exact request/multipart/action wire, response mapping, replay/history merge, terminal draft states, errors and missing optional messages. Frontend tests/build, then actual remote requests through the same Vite proxy and adapter. Token expiry is reported as an authentication failure, never worked around. This profile is for local development; production needs an authenticated server gateway, not embedded browser secrets.

## Results

- Initial exact supplied request: HTTP200, 6000d -> amount6000, pending recipient bank/account.
- Live adapter through Vite proxy: open200; text6000; retry same server message ID/version; save amount7000 and increased version; GET history mapped successfully. The test uses its own newly opened sessions, leaving the supplied session unchanged beyond the explicitly supplied message replay.
- Frontend38 tests and production build pass, including4 quick-reply regressions. An independent read-only review found equal-timestamp history ordering and unordered draft-state issues; both reproduced RED and passed after fixes. Terminal-block fallback and synthetic action echo order also have regressions. Scoped quick-reply review found no important regression.
- Initial optional image attempt received401 from the expired supplied token. After adding the verified identity flow, the actual adapter/proxy smoke passed again with native quick_reply/retry, text6000, save7000, replay/history and a multipart VietQR image returning ENOUGH_INFO/amount500000. Authentication is no longer blocked on a manually supplied token.
- Local proxy originally hit sandbox EACCES; approved restart with network access resolved it. No credentials detected in browser build output. Real browser interaction was not available.

## Direct AI integration

The Chat Azure URL is separate from AI. On 2026-11-17 the user supplied the public AI origin `https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io` and internal key. Direct POST `/internal/ai/v1/understand` returned 200 with schema_version 1 and prompt_version `understand.v3`; the existing typed Spring AI adapter accepts the response. `/openapi.json` returned 404, so no remote OpenAPI was captured. Credentials are stored only in ignored `.local/ai-remote.env`. `scripts/start-local.ps1 -SkipBuild -RemoteAi` loads the two allowed AI settings, skips the mock and forces Vite to local Chat mode. `node scripts/remote-ai-smoke.mjs` passed two-turn same-draft completion, committed replay, history and valid VietQR through Vite -> Java/Spring AI -> remote AI. This local setup uses H2/local lease. `/answer` and `/summarize` are not required in the current draft-only scope.

The local business adapter now defaults to the offline `sacompay` snapshot of `/banks`, `/beneficiaries?isSaved=true&pageSize=100&pageNumber=1` and `/mock/name-inquiry/v1/accounts` on the user-supplied `sacompay-mock` origin. It has 23 banks (22 transferable), 8 saved beneficiaries and 63 lookup accounts. Mother is CTG / NGUYEN THI MAI, and Anh Nam requires selection between MBB and BIDV. The AI still receives no saved contact list or snapshot transfer history. `scripts/refresh-demo-fixtures.mjs` renews a token in memory and captures complete JSON resources; it never persists a bearer. `legacy` is an explicit alternative for original regressions. All `start-local.ps1` modes now force local Chat; start Vite separately to select Azure Chat.

Remote amount evidence can quote the full sentence. Chat independently validates its amount tokens, requires one distinct monetary value, and rejects unexplained numeric alternatives; only explicitly labelled account identifiers are excluded from that numeric ambiguity check. Numeric bank codes without sufficient context conservatively require amount clarification. This was verified against the observed remote output for “Chuyển Anh Nam 500k”, rather than relaxing numeric type/evidence validation.
