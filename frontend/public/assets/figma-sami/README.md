# SAMI design assets

Phone top-up refresh 2026-12-01: section `8319:164864`, high-fidelity contexts
`8329:181848` and `8650:234041`. The supplied `9522:22522` is electricity payment.
`amount-vein-stroke.svg` (165.729 × 26.3925) and `amount-vein.svg`
(180.083 × 25.6871) retain their native root dimensions inside the recommended
denomination's clipped decorative layers. The recommendation has a “gợi ý” label
and no selected checkmark: the client must explicitly choose before submitting.
Other top-up business-screen contexts could not be fetched after the Figma
View-seat quota was reached; those screens keep the existing review UI.

Transfer handoff refreshed on 2026-12-01 from section `8238:43317` using
contexts `8238:61618`, `8304:162422`, `8815:74960`, `8246:101008` and
`8974:128639`. Source assets are stored locally; Figma URLs are not runtime dependencies.

- `chat-ambient.svg`: native 844.38 × 646.866, rotated inside its design wrapper.
- `chat-glow.svg`: native 575 × 430.838, clipped by the chat canvas.
- `chat-ellipse.svg`: native 430.266 × 430.266.
- `transfer-background.svg`: native 375 × 812.
- `chevron-right.svg`: native 20 × 20.

Recipient bank badges use dynamic bank initials while the banking API has no
logo URL. This avoids showing a sample bank logo against a different account.
Transfer review opens compactly; recipient/source/content rows open the existing
edit form. The demo confirmation remains explicit and does not execute a payment.

Source: Figma file `EAPNrzLwFFoyEuvZKk813U`, screen `8238:61618`, enclosing the
user-linked body `8238:61623`. Downloaded through Figma MCP on 2026-11-26.

Confirmation assets (background, close icon and support-card glow) come from
frame9023:63228. SVG root dimensions remain unchanged. Bank/source/recipient
content is dynamic business data; static bank logos from example accounts are
not substituted for a different recipient's actual bank.

- shape.png / shape-soft.png: legacy background images; current chat uses solid
  blurred shapes and the `chat-*` SVG layers listed above.
- glow.svg / ellipse.svg: legacy bottom glow assets.
- sami-orb.png: header identity orb, displayed in its original 22.4px slot.
- back.svg / transfer.svg: navigation icons at native20/24px.
- plus.svg / mic.svg: composer icons at native24px. Since2026-11-28, Mic/Stop
  supports browser Vietnamese dictation. Send is separate and always explicit.
- Be Vietnam Pro400/500/600/700: local Google Fonts files with OFL license.

Message attachments are dynamic user uploads. The sample attachment in the
Figma screen is not an application asset. OS status/home bars are omitted for
the web implementation. Transfer editing is available on demand on the business
screen; sample image tools are hidden from the normal chat surface.
