import * as m from 'motion/react-m'
import { useReducedMotion } from 'motion/react'
import type { ReactNode } from 'react'

const R = 42
const C = 2 * Math.PI * R

/**
 * A percent from Java drawn as a chalk ring, with a small mark at each limit (the rule, and the clear line if there is one).
 * Colour comes from the text colour, so the caller decides it from Java's status. Size comes from the class too.
 */
export function Ring({ percent, marks = [], className = 'size-26', children }: {
  percent: number | null; marks?: (number | null)[]; className?: string; children?: ReactNode
}) {
  const still = useReducedMotion()
  const gap = C * (1 - Math.min(100, percent ?? 0) / 100)
  return (
    <div className={`relative grid shrink-0 place-items-center ${className}`}>
      <svg viewBox="0 0 100 100" className="absolute inset-0 -rotate-90" aria-hidden="true">
        <circle cx="50" cy="50" r={R} fill="none" stroke="#EDE6D3" strokeOpacity="0.14" strokeWidth="7" />
        {percent !== null && percent > 0 && (
          <m.circle cx="50" cy="50" r={R} fill="none" stroke="currentColor" strokeWidth="7" strokeLinecap="round" strokeDasharray={C}
            initial={still ? false : { strokeDashoffset: C }} animate={{ strokeDashoffset: gap }} transition={{ duration: still ? 0 : 0.7, ease: 'easeOut' }} />
        )}
        {marks.filter((x) => x !== null).map((x) => (
          <line key={x} x1="93.5" y1="50" x2="99.5" y2="50" stroke="#EDE6D3" strokeWidth="3" strokeLinecap="round" transform={`rotate(${x * 3.6} 50 50)`} />
        ))}
      </svg>
      <div className="relative text-center">{children}</div>
    </div>
  )
}
