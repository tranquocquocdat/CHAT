# Lombok and entity builders

**Goal:** Reduce Java entity boilerplate with Lombok and named builders while preserving JPA construction, assigned-ID lifecycle and all existing behavior.

- [x] Add provided/optional Lombok at the Spring Boot BOM version, explicit annotation processing and runtime-JAR exclusion.
- [x] Replace entity getters and protected no-arg constructors with @Getter/@NoArgsConstructor; put @Builder on the existing creation constructors so ACTIVE/PROCESSING/nextSeq defaults remain unchanged. Keep Persistable IDs, callbacks and composite-key equality explicit.
- [x] Use entity builders in ChatRepository. Keep current constructors available for compatibility and existing persistence tests. AI records already express their data concisely and remain records.
- [x] Clean verify, inspect packaged runtime, exercise remote draft/corrections and request read-only review. Document and commit only task paths, preserving the staged IDE file.

No schema, DTO/wire, transaction, fixture or business-rule change is intended. Existing76 tests pin both production builder paths and constructor compatibility; no implementation-mirroring tests are added for generated getters.

**Results:** Boot BOM resolves Lombok1.18.42. Clean verify passed76 tests and51 Java format checks; JAR contains four compiled entity builders and no Lombok runtime library. Packaged application startup and remote-ai-smoke/objection-smoke passed. Fresh read-only review found no actionable issue in constructors, default values, lifecycle, composite IDs, builder argument wiring or Maven configuration. Commit only this task's paths; preserve the unrelated staged IDE file.
