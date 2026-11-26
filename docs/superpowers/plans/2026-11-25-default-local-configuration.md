# Default local startup configuration

**Goal:** Run ChatApplication directly in IntelliJ without profile arguments, with environment-specific YAML files and Azure remaining the AI default.

**Design:** Common application.yml declares spring.profiles.default=local. application-local.yml owns H2/Liquibase and imports the ignored private ai-remote.env as properties from repository/module working directories. application-demo.yml owns Oracle. Explicit unsupported profiles remain blocked. Existing invalid Active profiles text in IntelliJ must be cleared once; YAML cannot override malformed command-line settings.

- [x] Add failing runtime profile tests: default local, explicit Oracle demo, unsupported profile denied.
- [x] Split YAML, keep private credentials outside tracked files, align test-only local database settings.
- [x] Update IntelliJ and provider instructions.
- [x] Verify complete Java suite and real startup without profile/key arguments; stop only the probe afterward so port 8080 remains available for the user.

**Evidence:** Before the change, the no-profile test fails at DemoSecurity. After the change, all seven runtime-profile/provider tests pass.

**Final validation:** Maven verify: 164 tests, no failures/errors, formatter check passed. Node configuration/banking: 10 tests passed. Packaged JAR started from both repository root and module with no profile argument, no AI key environment variable; ignored private file imported successfully, open/close chat passed. Probes used dynamically assigned ports and were stopped. A first probe encountered an unrelated occupied fixed port; rerunning with port=0 eliminated the probe collision without touching any other process.
