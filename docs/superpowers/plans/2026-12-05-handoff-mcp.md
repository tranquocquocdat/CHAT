# Local handoff MCP setup

User explicitly requested short planning followed by immediate local execution.

- [x] Inspect Windows, Codex, runtime and real Git metadata; consult current official MCP/tunnel documentation before installation. Personal account confirmed by user; exact ChatGPT plan and Platform tunnel permissions remain unconfirmed.
- [x] Create a dedicated ignored shared-context/handoff.md with safe Git facts, durable decisions, tests and pending work. Document the update-handoff convention in AGENTS.md.
- [x] Build one parameterless read-only get_handoff tool with official MCP SDK v2 over stdio. Seven tests plus real stdio smoke pass; update probe preserves human decisions/current code. Independent read-only review clean.
- [x] Download the official Windows tunnel client locally, verify release checksum and inspect CLI help. Prepare offline profile template and secure credential input/restart commands; no public forwarding, firewall rule or codex mcp add. Corrected and verified Windows PS5 native argument quoting.
- [ ] Configure runtime credential and verify actual tunnel. Actual profile exists and Windows-encrypted credential decrypts. Local doctor passes, but metadata and polling return HTTP 401 from OpenAI; runtime stopped after diagnosis. Local health/ready 200 does not prove remote authorization. Waiting for the user to re-enter a valid complete runtime secret for the correct Personal organization with Tunnels Read+Use. Association, successful polling and ChatGPT tool discovery remain unverified; exact steps/restart commands are in tools/handoff-mcp/README.md.
- [ ] Verify a random code through ChatGPT, rotate locally after the first correct read, verify the new code from the same chat. Local tests do not satisfy this gate. Leave end-to-end pending until both reads are evidenced.

Work on main, preserve existing dirty work. No commit, business-source modification, Java/React restart or IDE interruption. The prior local-image upload request remains pending; exploratory reads only, no upload implementation has been made.
