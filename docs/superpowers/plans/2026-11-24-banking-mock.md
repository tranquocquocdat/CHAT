# Banking HTTP mock implementation

Use the existing SacomPay fixture snapshot for four internal HTTP APIs: accounts,
beneficiaries, banks and destination name inquiry. Run a separate dependency-free
Node service on port 8092. Keep AI integration and user edits unchanged.

Chat's Fixtures facade will delegate these four data groups to a typed HTTP client
when BANKING_BASE_URL is set. Existing direct fixture constructors remain available
for unit tests. No silent fallback to fixture data on HTTP failures. Bank aliases
are cached as the static directory; account, beneficiary and inquiry requests go
over HTTP. Mock credentials are separate from AI credentials.

Add start-banking-demo.ps1 as an orchestrator around the user's existing startup
script, avoiding edits to their in-progress AI and startup changes. Add the mock
to Compose, tests, documentation and a standalone Postman collection.

- [x] Test the HTTP mock: authentication, profiles, bank support, zero-preserving
      account numbers, correct bank/account lookup, unknown accounts and bad input.
- [x] Implement HTTP client/facade integration; verify failures cannot become
      successful lookups or fallback silently.
- [x] Launch with the new orchestration script; run Java/Node tests, live Chat
      smoke and mock Postman collection. Keep unrelated user changes uncommitted.
