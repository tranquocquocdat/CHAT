# Deduplicate feature models

Approved scope: remove redundant Form containers and BeneficiaryChoice; retain
shared banking models and intent-specific AI projections.

- TransferDraftState and TopupDraftState now compute missingFields directly.
- Processor calls no longer copy the draft into a second data object.
- Generated BeneficiaryOption replaces the identical handwritten record.
- BeneficiaryOptions.copy deep-copies mutable elements for draft/response snapshots.
- Null option lists remain null in draft copies; response defaults stay unchanged.
- Both features retain five core roles. No base framework or additional DTO added.
- OpenAPI, AI contract, migrations, database schema and request hashes unchanged.

Verification: full Maven verify BUILD SUCCESS, 303 tests, no failures/errors/skips;
format and layout 5/5 passed. Regression covers independent mutable option snapshots.
Log: `.local/dedup-final.log`. No automatic commit or DB reset.
