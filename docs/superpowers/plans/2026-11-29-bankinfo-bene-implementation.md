# BankInfo/Bene Implementation Plan

> Execute inline with superpowers:executing-plans. User selected two clients using the existing mock contract.

**Goal:** Isolate external source-account and beneficiary calls without changing the FE contract or DB.

**Architecture:** Typed BankInfoClient and BeneClient with independent configuration; Fixtures remains the local/demo adapter implementing BankingData. Processors depend on BankingData. Existing BankingClient retains directory, inquiry and topup configuration.

**Tech Stack:** Java 21, Spring Boot, Java HttpClient, typed records, existing mock HTTP API.

**Spec:** [design](2026-11-29-bankinfo-bene-design.md).

## Constraints

Work on main, preserve user changes and migrations. No AI secrets in banking. No HTTP under DB transactions. No upstream-error fallback to local accounts/beneficiaries. Mock paths are not a production contract.

## Tasks

- [x] Add failing HTTP tests for independent URLs/keys, owner encoding, empty lists, invalid balances and beneficiary data, HTTP failures.
- [x] Add `banking/BankingData.java`, `Beneficiary.java`, `Recipient.java` as internal boundary types; move shared text normalization out of demo.
- [x] Add `banking/BankInfoClient.java`, `BeneClient.java`, shared HTTP transport and wire DTO records/mapping. Remove duplicate account/beneficiary HTTP code from `demo/BankingClient`.
- [x] Wire separate YAML settings, retain BANKING_BASE_URL compatibility for demo scripts; change Fixtures and processors to use the boundary. Validate sources against the current fetched list, including stale source snapshots.
- [x] Update tests/docs/Postman instructions for configuring the two mock-backed clients. FE response and DB unchanged.
- [x] Run format, Maven verify, banking mock tests, diff checks; review credentials, ownership, data validation and unchanged flow.

## Review focus

Owner must come from authenticated Chat context. Empty data is not transport failure. Account identifiers preserve leading zeroes. A service must never receive the other service's key. Source ref not found must not cause a null dereference or keep a ready draft.

## Execution record

User approved mock-first split on 2026-11-29. Actual production DTO/auth mapping deferred until contracts are supplied.

Verification: Maven verify PASS (149 tests), banking mock PASS (7 tests), isolated Spring application smoke PASS for three owners using two independent mock URLs/keys. Read-only review reported no actionable findings. Secret scan PASS (353 files), git diff --check PASS. Temporary application and mocks stopped; existing demo/IntelliJ untouched.
