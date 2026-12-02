import { Fragment } from 'react';

const highlights = /(chụp ảnh|gửi ảnh|dán thông tin chuyển tiền|mệnh giá \(VND\))/g;
function words(text: string) {
  return text.split(highlights).map((part, index) =>
    /^(chụp ảnh|gửi ảnh|dán thông tin chuyển tiền|mệnh giá \(VND\))$/.test(part)
      ? <strong key={index}>{part}</strong> : <Fragment key={index}>{part}</Fragment>);
}

/** Presentation only: business decisions use the typed draft, never these words. */
export function SamiText({ text }: { text: string }) {
  const lines = text.split('\n');
  if (!lines.some(line => /^[-•] /.test(line))) return <p className="message-text">{words(text)}</p>;
  const blocks: React.ReactNode[] = [];
  for (let index = 0; index < lines.length; index++) {
    if (!lines[index].trim()) continue;
    if (/^[-•] /.test(lines[index])) {
      const items = [];
      while (index < lines.length && /^[-•] /.test(lines[index])) {
        items.push(<li key={index}>{words(lines[index].slice(2))}</li>); index++;
      }
      index--;
      blocks.push(<ul key={`list-${index}`}>{items}</ul>);
    } else blocks.push(<p key={index}>{words(lines[index])}</p>);
  }
  return <div className="message-text sami-rich-text">{blocks}</div>;
}
