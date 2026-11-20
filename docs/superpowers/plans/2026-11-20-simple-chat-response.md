# Simplify the completed-turn response

Keep chat_id, turn_id, phase, image_enabled, user_message and assistant_message. Render only assistant_message.blocks; the authoritative active_draft marker lives on that message, also when null after cancellation. Draft status lives on the transfer_draft block. POST messages use the same message shape as GET history. Keep existing message IDs, sequencing, draft versions, idempotency and transaction boundaries.

- Add failing API and persistence regressions for the six-field envelope and legacy replay projection; assert history reuses the same assistant message.
- Remove duplicate envelope fields in ChatRepository and normalize completed legacy replay JSON on read without modifying stored data. Align the prepared v2 DTO/converter.
- Align frontend PostResponse, local controller, remote adapter and tests. Keep raw Azure contract unchanged; adapt its output to the shared frontend model.
- Update generated local OpenAPI, Postman scripts, local/adapter smokes and integration docs. Keep history message blocks intact.
- Run Java package/tests, frontend tests/build, both fixture flows, Newman and browser/Swagger checks. Commit only task changes; do not run whole-repository Java formatting over pre-existing unformatted files.

Completed: six-field API regression first failed on the duplicate fields; the remote-adapter regression also failed before changes. Final Java package passed89 tests; frontend41 tests/build passed. Legacy mock13 groups, SacomPay/objection smokes, Newman28 requests/101 assertions, Chrome8 desktop/mobile cases and Swagger Authorize/Execute passed. Fresh read-only review found no important introduced defects. Raw Azure and AI OpenAPI stayed unchanged. Prepared v2 DTO follows its existing naming conventions and now puts the active marker on the message; unrelated pre-existing v2 draft-conversion limitations remain outside this change.
