import { LazyMotion, MotionConfig, domAnimation, useReducedMotion } from 'motion/react'
import * as m from 'motion/react-m'
import type { ReactNode } from 'react'

// Motion is decoration: short, never in the way of a tap, and off when the device asks for reduced motion.

export function MotionRoot({ children }: { children: ReactNode }) {
  return <LazyMotion features={domAnimation} strict><MotionConfig reducedMotion="user">{children}</MotionConfig></LazyMotion>
}

/** A new page is uncovered from left to right, like a duster crossing the board. */
export function PageWipe({ id, children }: { id: string; children: ReactNode }) {
  const still = useReducedMotion()
  return (
    <m.div key={id} initial={still ? false : { clipPath: 'inset(-5% 100% -5% -5%)' }}
      animate={{ clipPath: 'inset(-5% -5% -5% -5%)', transitionEnd: { clipPath: 'none' } }} transition={{ duration: 0.32, ease: 'easeOut' }}>
      {children}
    </m.div>
  )
}

/** Cards arrive one after another. `order` is the position on the page. */
export function Arrive({ order = 0, className, children }: { order?: number; className?: string; children: ReactNode }) {
  return (
    <m.div className={className} initial={{ opacity: 0, y: 14 }} animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.3, delay: Math.min(order, 6) * 0.05, ease: 'easeOut' }}>{children}</m.div>
  )
}
