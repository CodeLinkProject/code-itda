import type { ReactNode } from 'react'

const paths = {
  book: <><path d="M12 7v14m0-14C8 4 4 4 2 5v14c3-1 7 0 10 2 3-2 7-3 10-2V5c-2-1-6-1-10 2Z" /><path d="M6 9h2m8 0h2" /></>,
  home: <><path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z" /><path d="M9 21v-6h6v6" /></>,
  map: <><path d="m3 6 6-3 6 3 6-3v15l-6 3-6-3-6 3V6Z" /><path d="M9 3v15m6-12v15" /></>,
  chart: <><path d="M3 3v18h18M8 16v-4m5 4V7m5 9v-7" /></>,
  settings: <><path d="M4 7h16M4 12h16M4 17h16" /><circle cx="8" cy="7" r="2" fill="currentColor" /><circle cx="16" cy="12" r="2" fill="currentColor" /><circle cx="10" cy="17" r="2" fill="currentColor" /></>,
  arrow: <path d="M4 12h15m-6-6 6 6-6 6" />,
  back: <path d="M20 12H5m6-6-6 6 6 6" />,
  review: <><path d="M3 11a9 9 0 1 1 2 7m-2-7V5m0 6h6" /><path d="M12 7v5l3 2" /></>,
  check: <path d="m5 12 4 4L19 6" />,
  cross: <path d="m6 6 12 12M18 6 6 18" />,
  database: <><ellipse cx="12" cy="6" rx="8" ry="3" /><path d="M4 6v12c0 1.7 3.6 3 8 3s8-1.3 8-3V6M4 12c0 1.7 3.6 3 8 3s8-1.3 8-3" /></>,
  link: <><path d="M13 5h6v6m0-6-8 8" /><path d="M19 13v6H5V5h6" /></>,
  code: <><path d="m8 6-6 6 6 6m8-12 6 6-6 6M14 4l-4 16" /></>,
  info: <><circle cx="12" cy="12" r="9" /><path d="M12 11v5m0-8h.01" /></>,
  flag: <><path d="M5 21V4m0 1c5-4 9 4 15 0v11c-6 4-10-4-15 0" /></>,
} satisfies Record<string, ReactNode>

export type LearningIconName = keyof typeof paths

export function LearningIcon({ name, size = 20 }: { name: LearningIconName; size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {paths[name]}
    </svg>
  )
}
