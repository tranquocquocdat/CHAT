# Prepare explicit client I/O boundaries

Approved scope: organize code for future concurrent reads, without enabling async banking now.

- [x] Pin duplicate bene reads with a regression (RED: two calls instead of one).
- [x] Make TransferProcessor load one beneficiary snapshot for matching and options.
- [x] Pass the typed list into BeneficiaryOptions; remove its BeneClient dependency.
- [x] Group independent catalog/provider reads before topup draft mutations.
- [x] Keep conditional lookups, synchronous client contracts and DB fencing intact.
- [x] Document the dependency graph and future executor/context/timeout boundaries.
- [x] Run full verification and record results.

Verification: Maven verify BUILD SUCCESS, 308 tests with zero failures/errors/skips;
format and layout 6/6 passed. Regression observed two Bene calls before the change
and one afterwards. No API/schema/migration diff. Log: `.local/client-parallel-ready.log`.

No unused executor, new facade, generic async framework or speculative calls added.
