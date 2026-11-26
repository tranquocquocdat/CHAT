# Remote Chat adapter

The remote Azure Chat Service is separate from the Azure AI `/understand`
endpoint. The default demo runs React → local Java Chat → configured AI. Remote
Chat remains an optional development adapter selected with VITE_CHAT_MODE=remote.
See [the current typed flow](typed-chat-flow.md) for local Chat behavior.

## Boundary and supported behavior

`frontend/src/remote-api.ts` accepts the same text/image/EDIT_DRAFT inputs used by
the main UI and returns compact messages with text plus the current draft/null.
The remote wire contract remains in
[remote-chat-service.openapi.json](../contracts/remote-chat-service.openapi.json).

| Operation | Remote wire and adapter behavior |
| --- | --- |
| Open | POST `/sami/v1/chats` with language; normalize greeting_message |
| Text | client_message_id and lowercase type text |
| Image | Multipart JSON message plus binary image |
| Form edit | Lowercase action save with draft_id/draft_version/fields |
| Response | Normalize user_message/message/drafts and raw text/draft blocks to `{chat_id,messages:[user,sami]}` |
| History | Normalize the full ordered server list and return local cursor pages by message ID |
| Close | Clear local adapter state; the published remote API has no DELETE |

No quick-reply, option-selection or payment action is exposed by the current UI.
Raw remote notices become message text. Rich field/source hints remain outside the
shared model. Stable server IDs, client associations, equal-timestamp ordering and
terminal draft/null state are preserved for replay/history. Banks and source
accounts absent from the remote API are not fabricated from local catalogs.

## Proxy authentication

Vite proxies `/remote-chat` to the configured service. Private endpoint settings,
passcode, device information and identity credentials remain in server-side
non-VITE environment variables or ignored frontend/.env.development.local.
Browser code receives no provider key or JWT from these configuration files.

`frontend/remote-auth.ts` checks demo access with the Chat passcode endpoint, then
requests a token from the configured identity service using only the fake customer
ID. It caches the token in memory and renews before expiry with one concurrent
login. It does not sign JWTs or replay business POSTs automatically. Static tokens
are optional; authentication failures are surfaced to the client. Production
identity/gateway deployment is outside this demo.

## Checks

Adapter/auth unit tests cover normalized compact responses, stable retry IDs,
multipart images, form edits, cursor pages, terminal state and destination-specific
credentials. They use local test servers or mocked fetch; they do not establish
remote uptime.

With the configured Vite proxy already running, the optional live smoke is:

```powershell
node scripts/remote-chat-smoke.mjs
# Add the image request only when required:
$env:REMOTE_CHAT_SMOKE_IMAGE='1'
node scripts/remote-chat-smoke.mjs
```

The script opens its own remote session, sends an explicit transfer amount,
replays the same request, edits the amount, reads history and optionally sends an
image. Current script checks use the compact adapter model. Older wire experiments
and results are preserved in [verification.md](verification.md); historical quick
reply results do not describe current UI features or a new live verification run.

For the Java Chat AI connection, use [ai-providers.md](ai-providers.md),
[AI OpenAPI](../contracts/ai-service.openapi.json) and
[banking-mock.md](banking-mock.md). Local Chat coordination uses DB row locking,
not the remote adapter's in-memory display cache.
