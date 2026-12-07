# Mobile Prefix Review Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Correct and fully test the five-network test catalog and phone normalization, while preserving external provider resolution in production.

**Architecture:** PhoneNumbers only normalizes/validates Vietnamese mobile number format. Production MobileTopupProcessor requests the provider from BankingData only for a present valid phone; it never infers a provider from a prefix. FixturePhoneProviders remains test-only and maps 35 reference prefixes to five networks, including missing Vietnamobile 052 and Viettel's 2026 auction rights for 095. Auction rights do not verify commercial top-up availability.

**Tech Stack:** Java 21, Spring Boot, JUnit parameterized tests.

**Spec:** User explicitly selected Viettel, VinaPhone, MobiFone, Vietnamobile and Gmobile; exclude additional MVNOs. Existing typed API/AI/DB contracts remain unchanged.

## Constraints / review focus

- Work on main and preserve dirty changes; no commit/restart/IDE target changes.
- No runtime hardcoded carrier catalog, new upstream endpoint, fallback provider or AI call.
- Prefix allocation does not establish current operator after MNP or partnership migration; the business adapter remains authoritative.
- Accept existing domestic/+84/84 formats, add 0084 and Unicode spacing; retain ten ASCII mobile digits with local 0. Reject malformed/legacy eleven-digit/non-Vietnamese input; do not silently convert old subscriber numbers.
- Null/invalid phone must not trigger operator lookup. A null provider clears old provider fields and keeps the draft incomplete.
- No schema, enum, payload, fee/denomination, source/balance or result-execution changes.

## Task 1: Normalize and resolve the five-network scope

Files: utils/PhoneNumbers.java, client/banking/BankingData.java (contract comment), feature/topup/MobileTopupProcessor.java; test FixturePhoneProviders.java, TopupRulesTest.java, MobileTopupProcessorTest.java; docs/mobile-topup.md and verification.md.

- [x] Pin all 35 reference prefixes and invalid/unsupported fixture inputs; verify 052 and 095 fail on the old table.
- [x] Pin existing formats plus 0084/Unicode spacing; observe new accepted forms fail before the change, including strip compatibility.
- [x] Pin skip-lookup for missing phone, upstream operator overriding prefix assumptions, and clearing an unsupported provider on phone edit.
- [x] Reuse shared normalization in existing entry paths and fixture validation; add 052/095 and skip absent-number lookup.
- [x] Run targeted topup tests, then full fmt/verify in .local/mobile-prefix-build. Final release verify: 287 tests, 0 failures/errors/skips, BUILD SUCCESS and explicit Maven exit 0; topup rules/processor contribute 61 tests.
- [x] Review source, unchanged contract snapshots and documentation with official references, including MNP/Gmobile limitations. Both independent-review findings reproduced and fixed; 122 protected snapshots unchanged. No claim that prefix matching verifies an active subscriber.
