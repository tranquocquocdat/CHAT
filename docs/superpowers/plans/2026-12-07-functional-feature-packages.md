# Organize feature roles by function

Status: rolled back at the user's request. Updater and ReplyComposer are again
colocated with Processor/State/AiFields in each business feature. The prior
verification below records the experiment, not the current package layout.

User asked to group applyAI/applyChanges/replies by function rather than keep every
role inside a business-specific package. Existing implementation is preserved.

- [x] Move both DraftUpdater classes to feature/apply.
- [x] Move both ReplyComposer classes to feature/reply.
- [x] Update imports, including previous same-package references in main/tests.
- [x] Keep MessageService shared; do not introduce an unused interface or registry.
- [x] Update layout checks and source documentation.
- [x] Verify the full build and API/code-catalog/layout checks.

Business-specific field rules remain separate classes. No request/response, AI
contract, database schema or asynchronous behavior changes are intended.

Verification: isolated clean Maven verify BUILD SUCCESS, all 308 tests passed; format passed and layout/code-catalog checks 8/8. No contract/schema/migration diff. Log: `.local/function-packages-verify.log`. No commit or deployment performed.
