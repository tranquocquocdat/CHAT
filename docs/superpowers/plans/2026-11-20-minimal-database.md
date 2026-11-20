# Match minimal database design

Confluence page2542272525 (latest read2026-11-20) is authoritative for the requested minimal schema. Four tables: session pointer, messages with immutable historical draft snapshots, turns with ID/version fencing and current draft rows. Keep JPA/Liquibase, two short transactions, HTTP mock and the existing six-field API response.

- Add persistence and migration regressions for one mutable draft row, same-version different-ID fencing, FAILED/close behavior, upgrade conservation and repeat startup.
- Replace draft-version entity/repository with TransferDraft; session stores only current_draft_id. Fence both current ID/version plus attempt; each new draft starts version1. Use PENDING/COMPLETE/FAILED and block failed retries.
- Add forward Liquibase migration, preflight old snapshot preservation, backfill current rows/pointers/base IDs, retain messages/replays, enforce document constraints; stop before destructive work on ambiguous data.
- Verify migration on a stopped database copy/backup before using the original. Run Java suites, packaged mock smokes, Postman and browser checks. Update local and Confluence status honestly; Oracle remains unverified without live infrastructure.

Completed:96 Java tests; copy migration and repeat startup preserve2307 messages/927 replays/397 latest drafts; original local upgrade validated;13 legacy smoke groups, SacomPay/objection smokes,28 Postman requests/101 assertions and8 browser cases pass. Independent review findings on stale takeover and Oracle CLOB CHECK were fixed and rereview approved. Oracle uses a trigger rather than LOB CHECK; live Oracle verification remains outstanding.
