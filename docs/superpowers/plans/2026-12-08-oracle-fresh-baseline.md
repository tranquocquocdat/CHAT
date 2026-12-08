# Oracle fresh baseline

Owner confirmed a new schema without data. Add a separate Liquibase baseline creating the current four tables directly; no Java data-conversion changes and no legacy columns. Point application-sacompay.yml to the new entrypoint, with an explicit changelog override. Preserve the applied legacy changelog/SQL/Java classes byte-for-byte and keep local legacy tests.

Use XML createTable/PK/FK/index changes for dialect-specific type generation. Oracle replay CLOB integrity uses one unsplit PL/SQL trigger; H2 test counterpart uses a check constraint. Preserve current state/operation/version/idempotency constraints, no seed/demo data or sequence/identity allocation. Fresh baseline must reject existing Chat tables, and rerunning must not alter data.

Verify fresh H2 schema/constraints and repeat application, legacy upgrades, Spring JPA validation on fresh schema, offline Oracle SQL output, full Maven verification and historical migration checksums. Offline/H2 checks do not certify Oracle execution; no real Oracle connection or destructive operation is performed.
