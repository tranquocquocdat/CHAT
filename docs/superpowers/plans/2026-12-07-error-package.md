# Consolidate API errors and HTTP body advice

User authorized removal of the handwritten controller package and consolidation
of error codes/handling. Preserve HTTP statuses, headers, errors[] payload,
showMessage policy, localization and framework-error handling.

- [x] Move ErrorCode and ErrorResponses beside business exceptions.
- [x] Move/rename ApiErrors to common/exception/ApiExceptionHandler.
- [x] Keep one shared response factory for servlet filters and the exception advice.
- [x] Move body advice to common/request; remove empty handwritten controller folders.
- [x] Update imports, same-package tests, layout and numeric-code verification scripts.
- [x] Update architecture/source instructions; leave generated controllers unchanged.
- [x] Run clean Maven verify, layout and code-catalog checks.

Do not combine body parsing with error handling; these are different Spring hooks.
No additional error registry, reflection dispatch or DTO added.

Verification: all 308 Java tests passed; layout + numeric code catalog 8/8 passed. Final format/package verify BUILD SUCCESS after formatting only. Logs: `.local/error-layout-verify.log`, `.local/error-layout-package.log`. Contract, migration and schema files unchanged. Default IDE target was not cleaned; use a clean/rebuild before launching after package moves.
