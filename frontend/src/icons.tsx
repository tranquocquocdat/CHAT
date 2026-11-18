import type { CSSProperties } from 'react';

type IconName =
  | 'arrow'
  | 'arrow-down'
  | 'arrow-up'
  | 'wallet'
  | 'grid'
  | 'card'
  | 'chat'
  | 'qr'
  | 'shield'
  | 'bell'
  | 'chevron'
  | 'close'
  | 'image'
  | 'send'
  | 'check'
  | 'clock'
  | 'sparkles'
  | 'logout'
  | 'plus'
  | 'help'
  | 'refresh'
  | 'download';
const paths: Record<IconName, React.ReactNode> = {
  arrow: (
    <>
      <path d="M5 12h14M13 6l6 6-6 6" />
    </>
  ),
  'arrow-down': (
    <>
      <path d="M12 4v16M6 14l6 6 6-6" />
    </>
  ),
  'arrow-up': (
    <>
      <path d="M12 20V4M6 10l6-6 6 6" />
    </>
  ),
  wallet: (
    <>
      <path d="M20 8V5H5a3 3 0 0 0 0 6h16v9H5a3 3 0 0 1-3-3V8" />
      <path d="M21 12h-6v5h6M17 14.5h.01" />
    </>
  ),
  grid: (
    <>
      <rect x="3" y="3" width="7" height="7" rx="1.5" />
      <rect x="14" y="3" width="7" height="7" rx="1.5" />
      <rect x="3" y="14" width="7" height="7" rx="1.5" />
      <rect x="14" y="14" width="7" height="7" rx="1.5" />
    </>
  ),
  card: (
    <>
      <rect x="2" y="5" width="20" height="14" rx="3" />
      <path d="M2 10h20M6 15h4" />
    </>
  ),
  chat: (
    <>
      <path d="M21 11.5a8.5 8.5 0 0 1-8.5 8.5H4l-2 2V11.5A8.5 8.5 0 0 1 10.5 3h2a8.5 8.5 0 0 1 8.5 8.5Z" />
      <path d="M7 11h10M7 15h6" />
    </>
  ),
  qr: (
    <>
      <path d="M9 3H3v6h6V3ZM21 3h-6v6h6V3ZM9 15H3v6h6v-6ZM15 15h3v3h3v3h-6v-3M21 12v3M12 3v3M3 12h3M9 12h6M12 15v6" />
    </>
  ),
  shield: (
    <>
      <path d="m12 3 8 3v6c0 4-5 8-8 9-3-1-8-5-8-9V6l8-3Z" />
      <path d="m8 12 3 3 5-6" />
    </>
  ),
  bell: (
    <>
      <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" />
    </>
  ),
  chevron: <path d="m9 5 7 7-7 7" />,
  close: <path d="m6 6 12 12M6 18 18 6" />,
  image: (
    <>
      <rect x="3" y="3" width="18" height="18" rx="3" />
      <circle cx="8" cy="8" r="1.5" />
      <path d="m3 17 6-5 4 4 3-3 5 4" />
    </>
  ),
  send: (
    <>
      <path d="m3 3 19 9-19 9 4-9-4-9ZM7 12h15" />
    </>
  ),
  check: <path d="m5 12 4 4L19 6" />,
  clock: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v5l3 2" />
    </>
  ),
  sparkles: (
    <>
      <path d="m12 3 2.5 6.5L21 12l-6.5 2.5L12 21l-2.5-6.5L3 12l6.5-2.5L12 3ZM20 2v4M18 4h4" />
    </>
  ),
  logout: (
    <>
      <path d="M9 4H4v16h5M14 8l4 4-4 4M9 12h12" />
    </>
  ),
  plus: <path d="M12 5v14M5 12h14" />,
  help: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M9 9a3 3 0 1 1 5 2c-2 1-2 2-2 3M12 17h.01" />
    </>
  ),
  refresh: (
    <>
      <path d="M20 8a8 8 0 1 0 0 8M20 3v5h-5" />
    </>
  ),
  download: (
    <>
      <path d="M12 3v12M7 10l5 5 5-5M4 16v5h16v-5" />
    </>
  ),
};

export function Icon({
  name,
  size = 20,
  style,
}: {
  name: IconName;
  size?: number;
  style?: CSSProperties;
}) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.7"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      style={style}
    >
      {paths[name]}
    </svg>
  );
}

export function SamiMark({ small = false }: { small?: boolean }) {
  return (
    <span className={`sami-mark${small ? ' small' : ''}`} aria-hidden="true">
      <span className="sami-eyes">
        <i />
        <i />
      </span>
      <span className="sami-smile" />
    </span>
  );
}
