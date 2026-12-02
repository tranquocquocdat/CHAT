# Align React transfer UI to Figma handoff

Reference EAPNrzLwFFoyEuvZKk813U / 8238:43317, session
3e7cf258-900a-4c6c-9020-d0cf737c7efb. Scope: existing chat text/image, missing
fields, saved recipient selection, processing, and editable business review.
Real execution/MFA/result services remain outside the current integration.

Use high-fidelity contexts from nodes 8238:61618, 8304:162422, 8815:74960,
8246:101008, 8974:128639; screenshot is reference, never an implementation asset.

- Reuse existing React components and local Figma assets/fonts; obtain exact
  missing source assets through Figma MCP instructions.
- Align chat shell, message spacing, rich text, recipient choice card and composer;
  remove developer/status clutter from the main visual surface.
- Align transfer review typography, recipient/source summary and edit disclosure;
  keep validation, retry and API behavior intact.
- Verify full text/image/choice/edit/history flows and compare rendered screenshots
  at mobile/desktop. Share local preview and screenshot artifacts, not a public deploy.

Verified 2026-12-01:

- `npm test`: 60 tests passed; `npm run build`: TypeScript and Vite passed.
- `figma-ui-smoke.mjs`: 375/1440px, local images/fonts, no horizontal overflow,
  missing-field presentation and history prepend passed.
- `draft-options-smoke.mjs`: both widths; recipient/denomination selection sends
  a normal text message, hides selected options and opens the approved review.
- `business-handoff-smoke.mjs`: both tasks/both widths, auto handoff, edit,
  reopening and local confirmation without a financial request passed.
- `confirmation-edit-smoke.mjs`: recipient/amount edits mapped to typed ACTION.
- `paste-image-smoke.mjs`: Chrome clipboard image preview/removal and text paste.

Screenshots are in `.local/figma-sami-{375,1440}.png`,
`.local/figma-choices-{beneficiary,topup}-{375,1440}.png` and
`.local/figma-review-{transfer,topup}-{375,1440}.png`.
Device status bars and keyboards use the browser/OS. Bank initials are a dynamic
placeholder until the banking directory supplies bank logo URLs. Saving a new
beneficiary, MFA, actual payment and payment-result screens need their business
contracts and are not simulated by this UI change.
