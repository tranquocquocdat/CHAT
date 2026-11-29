# Vietnamese voice input

Scope: microphone in Sami -> browser speech recognition -> editable Vietnamese text -> explicit Send.
Do not capture Meet audio, send automatically, add speech APIs to BE or execute financial operations.
Browser recognition may use its online provider. Explain this in UI; no audio stored by Chat Service.

- [x] Test speech transcript composition, permission/network errors, limits, stop and stale callbacks.
- [x] Add a typed browser adapter and lifecycle controller, plus a small React hook.
- [x] Wire a separate Mic/Stop control; retain Send and image support, draft and retry contracts.
- [x] Verify mocked browser interaction, unit/build and existing live business handoff.

Use vi-VN, single recognition session, interim text preview. Disable sending/manual text edits during
listening; Stop completes the last result. Cancel/close must abort and ignore late events. Unsupported
browsers retain keyboard/image input with a clear explanation. Never silently truncate recognized
financial details when the text limit is exceeded. No live-user microphone recording during tests.
