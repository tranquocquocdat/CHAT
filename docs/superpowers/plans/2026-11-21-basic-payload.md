# Basic client payload

Keep the existing six-field envelope and message/blocks rendering. Whitelist draft_id, version, status, source_account, target_bank, target_account, beneficiary_name, amount, transfer_content, missing_fields. Keep text/notices, recipient selection and amount suggestions. Remove sources, field_states, review_ready, is_new_recipient, source_options/balances and action_button from the public draft view. Preserve the richer internal validation state and business rules.

Project both new messages and legacy history/replay through one immutable client-view helper. No database migration/rewrite. Existing frontend tolerates absent optional decoration; the basic source display stays available, additional account selection can be supplied by a separate catalog in future.

API regression first fails on old metadata. Verify Java and frontend suites, OpenAPI, Postman, packaged mock flows and Chrome before committing. No real transfer/remote AI deployment.
