# Image AI and transfer flow simplification

Implementation follows the user's request to send every accepted image, including
VietQR, to AI and simplify the existing transfer architecture.

Design: retain Chat-side QR decoding for validation and verified fallback, but
remove the QR-only AI bypass. Share UnderstandResponse directly. Introduce a typed
TransferDraft facade over the existing JSON document: business getters/setters are
typed, optional internal metadata stays in one attributes map, no additional DTO
mapping or schema migration. Preserve unknown persisted fields and copy input
documents before mutation. Separate action processing from AI processing. Keep
the documented v1 six-field FE response and remove unused v2 DTO conversion routes.

- [x] Add regression tests proving QR-only, QR+text and ordinary images invoke AI;
      preserve validated QR fallback on AI failure and retry replay behavior.
- [x] Add TransferDraft copy/typed-access tests, replace scattered field casts in
      transfer processing and helpers, keep database/wire representations stable.
- [x] Extract action and image processing methods; remove the unused v2 converter
      surface and verify one public response contract.
- [x] Update local API/flow docs, Postman descriptions and AGENTS with the explicit
      new image policy. Run Java tests, local mock smoke and Postman checks.
- [x] Review diff, commit verified changes and report results/limitations.
