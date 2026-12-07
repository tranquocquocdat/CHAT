# IMAGE parallel storage and AI

Approved by user: only IMAGE runs storage concurrently with AI, joins, and adds a usable image URL to the USER message. TEXT stays synchronous and does no storage work.

- [x] RED: IMAGE URL/download and concurrent start tests; retain TEXT/replay regression.
- [x] Storage returns StoredImage; authenticated download client/delegate/API; attachment.url optional and backward compatible.
- [x] ChatService submits only storage to an injected executor while AI stays on the request thread, preserving locale/customer context. Join before finish; persist USER attachment and replay atomically under existing fencing.
- [x] On storage failure discard processed draft, return existing error without URL; AI may already have run. AI failure still retains successful upload/URL. Retry COMPLETE does not submit jobs again.
- [x] Format/full verify, review, export OpenAPI, update docs and Postman guidance. No commit/restart or MCP work.

Use existing client/storage adapter, two short DB transactions, configurable storage timeout via existing turn budget; no shared entity or transaction on worker threads. Download checks active owner and saved attachment URL, never accepts a filesystem path. Local file paths stay private. No image rendering UI redesign in this task.

Verification: URL RED (parallel-red.log), focused GREEN31. Fresh review found timeout-vs-turn-deadline conflict; timeout test RED (parallel-timeout-red.log), separate budget fix GREEN in full fmt/verify301, zero failures/errors/skips (parallel-release.log). No deferred findings. FE build/layout5 passed. Existing AI/migration contracts unchanged; OpenAPI, attachment.url, frontend optional type and two Postman collections intentionally updated. Native execution on main, preserving earlier dirty changes; no commit/restart.
