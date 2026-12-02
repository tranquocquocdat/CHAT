/** Original decorative layers from the transfer handoff; no screenshot assets. */
export function SamiBackground() {
  return <div className="sami-design-background" aria-hidden="true">
    <div className="sami-shape sami-shape-main" />
    <div className="sami-shape sami-shape-soft" />
    <div className="sami-shape sami-shape-top" />
    <div className="sami-ambient"><img src="/assets/figma-sami/chat-ambient.svg" alt="" /></div>
    <div className="sami-bottom-glow"><img src="/assets/figma-sami/chat-glow.svg" alt="" /></div>
    <div className="sami-bottom-ellipse"><img src="/assets/figma-sami/chat-ellipse.svg" alt="" /></div>
  </div>;
}
