import type { ButtonHTMLAttributes, ReactNode } from 'react'
import { Link } from 'react-router-dom'
import type { Mood, Status, Zone } from '../api/types'

// Chalkboard building blocks. Status is always shown as a WORD next to its colour.

export function Panel({ children, className = '' }: { children: ReactNode; className?: string }) {
  return <section className={`chalk-panel p-5 md:p-6 ${className}`}>{children}</section>
}

export function Title({ children, sub }: { children: ReactNode; sub?: ReactNode }) {
  return (
    <header className="mb-6">
      <h1 className="chalk-rough font-chalk text-4xl font-bold leading-tight md:text-5xl">{children}</h1>
      {sub && <p className="mt-2 font-hand text-lg text-chalk-dim">{sub}</p>}
    </header>
  )
}

export function Label({ children }: { children: ReactNode }) {
  return <div className="font-hand text-sm uppercase tracking-wider text-chalk-dim">{children}</div>
}

const statusStyle: Record<Status, string> = {
  SAFE: 'text-chalk-green border-chalk-green/60',
  WARNING: 'text-chalk-yellow border-chalk-yellow/60',
  DANGER: 'text-chalk-red border-chalk-red/60',
  NO_CLASSES: 'text-chalk-dim border-chalk-dim/50',
}
const statusWord: Record<Status, string> = { SAFE: 'Safe', WARNING: 'On the edge', DANGER: 'Below the rule', NO_CLASSES: 'No classes yet' }

export function StatusTag({ status }: { status: Status }) {
  return (
    <span className={`inline-block rounded-sm border px-2 py-0.5 font-hand text-sm ${statusStyle[status]}`}>
      {statusWord[status]}
    </span>
  )
}

export const statusText = (s: Status) => statusStyle[s].split(' ')[0]

// The college's bands, always shown as words as well as colour.
const zoneStyle: Record<Zone, string> = {
  CLEAR: 'text-chalk-green border-chalk-green/60',
  CONDONATION: 'text-chalk-yellow border-chalk-yellow/60',
  NOT_ELIGIBLE: 'text-chalk-red border-chalk-red/60',
  NO_CLASSES: 'text-chalk-dim border-chalk-dim/50',
}
export const zoneWord: Record<Zone, string> = { CLEAR: 'Clear', CONDONATION: 'Needs condonation', NOT_ELIGIBLE: 'Not eligible', NO_CLASSES: 'No classes yet' }
export const zoneText = (z: Zone) => zoneStyle[z].split(' ')[0]
export const zoneRisk = (z: Zone) => (z === 'NOT_ELIGIBLE' ? 0 : z === 'CONDONATION' ? 1 : z === 'CLEAR' ? 2 : 3)

export function ZoneTag({ zone }: { zone: Zone }) {
  return <span className={`inline-block rounded-sm border px-2 py-0.5 font-hand text-sm ${zoneStyle[zone]}`}>{zoneWord[zone]}</span>
}

export function Btn({ variant = 'ghost', className = '', ...p }: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: 'main' | 'ghost' | 'quiet' }) {
  const v = {
    main: 'bg-chalk-yellow text-board-dark border-chalk-yellow hover:brightness-105',
    ghost: 'border-chalk/60 text-chalk hover:border-chalk-yellow hover:text-chalk-yellow',
    quiet: 'border-transparent text-chalk-dim hover:text-chalk',
  }[variant]
  return (
    <button
      {...p}
      className={`min-h-11 rounded-sm border-2 px-4 py-2 font-ui text-sm font-semibold transition disabled:cursor-not-allowed disabled:opacity-50 ${v} ${className}`}
    />
  )
}

export function Loading({ what = 'your board' }: { what?: string }) {
  return (
    <p className="animate-pulse py-10 text-center font-hand text-lg text-chalk-dim" role="status">
      Writing {what} on the board...
    </p>
  )
}

/** Empty chalk cards in the shape of the page, so nothing jumps when the numbers arrive. */
export function Skeleton({ what = 'your board', cards = 4 }: { what?: string; cards?: number }) {
  return (
    <div role="status">
      <span className="sr-only">Loading {what}</span>
      <div aria-hidden="true" className="grid animate-pulse gap-4 motion-reduce:animate-none md:grid-cols-2">
        {Array.from({ length: cards }, (_, i) => (
          <div key={i} className="chalk-panel p-5 md:p-6">
            <div className="h-3 w-24 rounded-sm bg-chalk/15" />
            <div className="mt-4 h-8 w-2/3 rounded-sm bg-chalk/15" />
            <div className="mt-4 h-3 w-1/2 rounded-sm bg-chalk/10" />
          </div>
        ))}
      </div>
    </div>
  )
}

export function ErrorBox({ error, retry }: { error: unknown; retry?: () => void }) {
  const msg = error instanceof Error ? error.message : 'Something went wrong.'
  return (
    <div className="chalk-panel border-chalk-red/50 p-5 font-hand text-lg" role="alert">
      <p className="text-chalk-red">{msg}</p>
      {retry && <Btn className="mt-3" onClick={retry}>Try again</Btn>}
    </div>
  )
}

export function EmptyData({ what }: { what: string }) {
  return (
    <Panel className="text-center">
      <p className="font-hand text-xl">Nothing here yet. Add your {what} and I'll fill this board.</p>
      <Link to="/app/data" className="mt-4 inline-block font-ui font-semibold text-chalk-yellow underline underline-offset-4">
        Go to Your data
      </Link>
    </Panel>
  )
}

export function Honesty({ asOf }: { asOf?: string | null }) {
  return (
    <p className="mt-6 text-sm text-chalk-dim">
      {asOf ? `Updated till ${fmtDate(asOf)}. ` : ''}Based on your imported data and check-ins. Confirm on the official portal.
    </p>
  )
}

/** Mate: a friend drawn in chalk. The mouth and brows follow the mood that Java decided. */
export function MateFace({ mood = 'neutral', size = 56 }: { mood?: Mood; size?: number }) {
  const mouth: Record<Mood, string> = {
    chill: 'M22 38 Q32 46 42 38',
    motivate: 'M21 37 Q32 49 43 37',
    careful: 'M23 40 Q32 42 41 39',
    nudge: 'M23 41 Q32 38 41 41',
    honest: 'M24 40 L40 40',
    neutral: 'M23 39 Q32 43 41 39',
  }
  const brow = mood === 'motivate' ? -3 : mood === 'nudge' || mood === 'honest' ? 2 : 0
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" aria-hidden="true" className="chalk-rough shrink-0">
      <g fill="none" stroke="#EDE6D3" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round">
        <circle cx="32" cy="33" r="21" />
        <path d="M13 26 Q20 9 34 11 Q48 12 52 26 Q44 19 32 19 Q21 19 13 26 Z" fill="#EDE6D3" fillOpacity="0.85" />
        <path d={`M20 ${27 + brow} L27 ${26 + brow}`} />
        <path d={`M37 ${26 + brow} L44 ${27 + brow}`} />
        <g className="mate-eyes">
          <circle cx="24" cy="31" r="1.6" fill="#EDE6D3" />
          <circle cx="40" cy="31" r="1.6" fill="#EDE6D3" />
        </g>
        <path d={mouth[mood]} stroke="#F1C84B" />
      </g>
    </svg>
  )
}

export function MateSays({ mood, children }: { mood?: Mood; children: ReactNode }) {
  return (
    <div className="flex items-start gap-4">
      <MateFace mood={mood} />
      <div className="font-hand text-xl leading-snug md:text-2xl">{children}</div>
    </div>
  )
}

const dayFmt = new Intl.DateTimeFormat('en-IN', { weekday: 'short', day: 'numeric', month: 'short' })
export const fmtDate = (iso: string) => dayFmt.format(new Date(iso + 'T00:00:00'))
export const fmtPct = (p: number | null) => (p === null ? 'no classes' : `${p}%`)
export const hhmm = (t: string | null) => (t ? t.slice(0, 5) : '')
