import type { ReactNode } from 'react'

// Our own line icons, drawn slightly uneven like chalk. They take the colour of the text around them.
const paths: Record<string, ReactNode> = {
  today: <><path d="M4 10.5 12.2 4 20 10.3" /><path d="M6 9.5V20h12.2V9.6" /><path d="M10 20v-5.6h4.2V20" /></>,
  attendance: <><path d="M4.2 5.4 19.8 5l.2 15-15.8.2z" /><path d="M8 3v4M16 2.8v4" /><path d="m8 13.4 3 3 5.3-6" /></>,
  planner: <><path d="M4 18.8c2.6-6 5.2-8.8 8-8.9 2.9 0 5.4 3 8 8.9" /><path d="M12 6.8V4M5.5 8.6 4 7M18.6 8.6 20.2 7" /><path d="M3 19.2h18" /></>,
  work: <><path d="M5 4.2h10.6L19 8v12H5.2z" /><path d="M8.4 11h7M8.4 15h4.8" /></>,
  gpa: <><path d="M4 4v16h16.4" /><path d="m7 15.6 4-4.4 3 2.4 5.2-6.8" /><path d="M15.8 6.6h3.6v3.6" /></>,
  data: <><path d="M12 15.4V4M7.8 8 12 3.8 16.3 8" /><path d="M4 14.6V20h16v-5.4" /></>,
  more: <><path d="M4 7h16M4 12.2h16M4 17.2h11" /></>,
  exit: <><path d="M13.6 4H5v16h8.6" /><path d="M10 12h10.4M17 8.2l3.6 3.8-3.6 3.8" /></>,
  close: <path d="m6 6 12.2 12M18 6 6 18.2" />,
  check: <path d="m5 12.8 4.6 4.6L19.4 6.6" />,
  chat: <path d="M4 5.2h16.2v11H11l-4.6 4v-4H4z" />,
}

export type IconName = 'today' | 'attendance' | 'planner' | 'work' | 'gpa' | 'data' | 'more' | 'exit' | 'close' | 'check' | 'chat'

export function Icon({ name, size = 22, className = '' }: { name: IconName; size?: number; className?: string }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round"
      strokeLinejoin="round" aria-hidden="true" className={`shrink-0 ${className}`}>{paths[name]}</svg>
  )
}
