import { useState } from 'react'
import type { ReactNode } from 'react'
import type { AttendanceSummary, SubjectAttendance } from '../api/types'
import { barTone, byRisk, inkTone, shortAdvice } from './attendance'
import { fmtPct } from './ui'

/** Every subject against the rule, most urgent first. A row opens to show more. */
export function Register({ s, more }: { s: AttendanceSummary; more: (x: SubjectAttendance) => ReactNode }) {
  const [open, setOpen] = useState<string | null>(null)
  return (
    <section className="register" aria-label="Attendance register">
      <div className="reg-row reg-head pt-4 text-xs text-ink-dim" aria-hidden="true">
        <span>Subject</span>
        <span className="relative h-9">
          <b className="absolute bottom-0 -translate-x-1/2 whitespace-nowrap text-ink-red" style={{ left: `${s.thresholdPercent}%` }}>{s.thresholdPercent}% rule</b>
          {s.clearPercent !== null && <b className="absolute top-0 -translate-x-1/2 whitespace-nowrap text-ink-green" style={{ left: `${s.clearPercent}%` }}>{s.clearPercent}% clear</b>}
        </span>
        <span className="text-right">What to do</span>
      </div>
      {[...s.subjects].sort(byRisk).map((x, i) => (
        <div key={x.subjectCode}>
          <button className="reg-row reg-line" aria-expanded={open === x.subjectCode} onClick={() => setOpen(open === x.subjectCode ? null : x.subjectCode)}>
            <span className="py-1 text-left"><b className="block leading-tight font-semibold">{x.subjectName}</b><small className="text-ink-dim">{x.attended} of {x.total}{x.part ? `, ${x.part.toLowerCase()} part` : ''}</small></span>
            <span className="reg-track">
              {x.percent !== null && <i className={`reg-bar ${barTone(x)}`} style={{ width: `${x.percent}%`, animationDelay: `${Math.min(i, 8) * 60}ms` }} />}
              <i className="reg-rule" style={{ left: `${s.thresholdPercent}%` }} />
              {s.clearPercent !== null && <i className="reg-rule reg-rule-clear" style={{ left: `${s.clearPercent}%` }} />}
              <b className={inkTone(x)}>{fmtPct(x.percent)}</b>
            </span>
            <span className={`text-right font-hand text-lg leading-tight font-bold ${inkTone(x)}`}>{shortAdvice(x)}</span>
          </button>
          {open === x.subjectCode && <div className="border-b border-ink/15 bg-note/35">{more(x)}</div>}
        </div>
      ))}
      <p className="px-4 py-3 text-sm text-ink-dim lg:px-6">Tap a subject to try "what if".</p>
    </section>
  )
}
