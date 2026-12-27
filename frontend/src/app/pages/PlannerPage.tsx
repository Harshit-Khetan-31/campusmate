import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { getSummary, planDaysOff } from '../../api/endpoints'
import type { PlannerResult } from '../../api/types'
import { useAuth } from '../../auth/useAuth'
import { Btn, ErrorBox, MateSays, Panel, Skeleton, Title, fmtDate, hhmm } from '../../components/ui'

const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const addDays = (d: Date, n: number) => { const x = new Date(d); x.setDate(x.getDate() + n); return x }

export default function PlannerPage() {
  const { user } = useAuth()
  const clear = user?.clearPercent ?? null
  const [stayClear, setStayClear] = useState(true)
  const tomorrow = addDays(new Date(), 1)
  const [from, setFrom] = useState(iso(tomorrow))
  const [to, setTo] = useState(iso(addDays(tomorrow, 13)))
  // The plan is there when the page opens, and again after every change of the range that is sent.
  const [range, setRange] = useState({ from, to })
  const plan = useQuery({ queryKey: ['plan', range, clear === null ? null : stayClear], queryFn: () => planDaysOff(range.from, range.to, clear === null ? undefined : stayClear), placeholderData: (old) => old })
  const preset = (days: number) => { const next = { from: iso(tomorrow), to: iso(addDays(tomorrow, days - 1)) }; setFrom(next.from); setTo(next.to); setRange(next) }
  const r = plan.data
  const subjects = useQuery({ queryKey: ['summary'], queryFn: getSummary }).data?.subjects
  const name = (code: string) => subjects?.find((x) => x.subjectCode === code)?.subjectName ?? code
  const field = 'min-h-11 rounded-sm border-2 border-chalk/40 bg-board-dark/60 px-3 text-chalk [color-scheme:dark] focus:border-chalk-yellow focus:outline-none'

  return (
    <div className="grid gap-6">
      <Title sub={clear !== null && stayClear ? `Which days can you take fully off and still stay clear (${clear}% or more) in every subject?` : 'Which days can you take fully off and still stay at your rule in every subject?'}>Bunk planner</Title>
      <Panel className="grid gap-4">
        <div className="flex flex-wrap gap-2">
          <Btn onClick={() => preset(7)}>Next 7 days</Btn>
          <Btn onClick={() => preset(14)}>Next 2 weeks</Btn>
          <Btn onClick={() => preset(30)}>Next month</Btn>
        </div>
        {clear !== null && (
          <fieldset className="grid gap-1">
            <legend className="text-chalk-dim">Plan to stay</legend>
            <label className="flex min-h-11 items-center gap-3"><input type="radio" name="stay" className="h-5 w-5 accent-[#F1C84B]" checked={stayClear} onChange={() => setStayClear(true)} />
              Clear: {clear}% or more in every subject (no condonation needed)</label>
            <label className="flex min-h-11 items-center gap-3"><input type="radio" name="stay" className="h-5 w-5 accent-[#F1C84B]" checked={!stayClear} onChange={() => setStayClear(false)} />
              Just at {user?.thresholdPercent}%: more days off, but below {clear}% you would have to apply for condonation</label>
          </fieldset>
        )}
        <div className="flex flex-wrap items-end gap-4">
          <label className="text-chalk-dim">From<br /><input type="date" className={field} value={from} onChange={(e) => setFrom(e.target.value)} /></label>
          <label className="text-chalk-dim">To<br /><input type="date" className={field} value={to} min={from} onChange={(e) => setTo(e.target.value)} /></label>
          <Btn variant="main" onClick={() => setRange({ from, to })} disabled={plan.isFetching}>{plan.isFetching ? 'Planning...' : 'Plan my days off'}</Btn>
        </div>
      </Panel>
      {plan.isLoading && <Skeleton what="your plan" cards={2} />}
      {plan.error && <ErrorBox error={plan.error} retry={() => plan.refetch()} />}
      {r && !plan.error && (
        <>
          <MateSays mood={r.fullDaysOff.length ? 'chill' : 'nudge'}>
            {r.fullDaysOff.length
              ? <>You can take <span className="text-chalk-yellow">{r.fullDaysOff.length} day{r.fullDaysOff.length === 1 ? '' : 's'}</span> fully off if you attend the rest.</>
              : 'No full day off fits in this range. Attend a bit more and check again.'}
          </MateSays>
          <PlanCalendar key={r.from + r.to + r.requiredPercent} r={r} name={name} />
          <section className="register">
            <h2 className="px-4 pt-4 font-hand text-2xl font-bold lg:px-6">Bunk budget in this range</h2>
            <div className="overflow-x-auto px-4 pb-4 lg:px-6">
              <table className="mt-2 w-full text-left">
                <thead className="text-sm text-ink-dim"><tr><th className="py-1 font-normal">Subject</th><th className="font-normal">Classes</th><th className="font-normal">Budget</th><th className="font-normal">Left after plan</th></tr></thead>
                <tbody>
                  {r.perSubject.map((p) => (
                    <tr key={p.subjectCode} className="border-t border-ink/15"><td className="py-2.5 pr-3 font-semibold">{name(p.subjectCode)}</td><td>{p.upcoming}</td><td>{p.skipBudget}</td><td className={`font-bold ${p.remainingBudget > 0 ? 'text-ink-green' : ''}`}>{p.remainingBudget}</td></tr>
                  ))}
                </tbody>
              </table>
              <p className="mt-3 text-sm text-ink-dim">Planned to keep every subject at {r.requiredPercent}% or more. {r.note}</p>
            </div>
          </section>
        </>
      )}
    </div>
  )
}

/** The range as a wall calendar. Days that can be taken fully off are circled; a tap shows the classes of that day. */
function PlanCalendar({ r, name }: { r: PlannerResult; name: (code: string) => string }) {
  const [picked, setPicked] = useState(r.fullDaysOff[0] ?? r.days[0]?.date ?? '')
  const first = new Date(r.from + 'T00:00:00')
  const cells: string[] = []
  for (let d = first; iso(d) <= r.to; d = addDays(d, 1)) cells.push(iso(d))
  const day = r.days.find((d) => d.date === picked)
  return (
    <section className="register grid lg:grid-cols-[3fr_2fr]" aria-label="Your plan as a calendar">
      <div className="p-4 lg:p-6">
        <div className="grid grid-cols-7 text-center text-sm text-ink-dim" aria-hidden="true">{['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].map((d) => <span key={d} className="pb-1">{d}</span>)}</div>
        <div className="grid grid-cols-7">
          {cells.map((c, i) => {
            const date = new Date(c + 'T00:00:00'), off = r.fullDaysOff.includes(c), busy = r.days.some((d) => d.date === c)
            return (
              <button key={c} disabled={!busy} aria-pressed={picked === c} aria-label={`${fmtDate(c)}${off ? ', can be a full day off' : busy ? ', has classes' : ', no classes'}`} onClick={() => setPicked(c)}
                style={i === 0 ? { gridColumnStart: ((date.getDay() + 6) % 7) + 1 } : undefined}
                className={`relative grid min-h-14 place-items-center border-t border-ink/15 sm:min-h-16 ${busy ? 'font-semibold hover:bg-note/40' : 'text-ink/45'} ${picked === c ? 'bg-note/60' : ''}`}>
                <span>{date.getDate()}{(i === 0 || date.getDate() === 1) && <small className="block text-[0.7rem] leading-none font-normal">{date.toLocaleDateString('en-IN', { month: 'short' })}</small>}</span>
                {off && <svg viewBox="0 0 60 50" className="pointer-events-none absolute inset-1 h-[calc(100%-0.5rem)] w-[calc(100%-0.5rem)]" aria-hidden="true"><path d="M34 6C14 4 5 14 6 27s14 18 27 17 23-10 21-22S40 4 24 9" fill="none" stroke="#b8452f" strokeWidth="2.6" strokeLinecap="round" vectorEffect="non-scaling-stroke" /></svg>}
              </button>
            )
          })}
        </div>
        <p className="mt-3 text-sm text-ink-dim">Circled days can be taken fully off. Grey days have no classes.</p>
      </div>
      {day && (
        <div className="border-t border-ink/15 bg-note/25 p-4 lg:border-t-0 lg:border-l lg:p-6" aria-live="polite">
          <h2 className="font-hand text-2xl font-bold">{fmtDate(day.date)}</h2>
          <p className={`font-hand text-lg ${r.fullDaysOff.includes(day.date) ? 'text-ink-green' : 'text-ink-red'}`}>{r.fullDaysOff.includes(day.date) ? 'Can be a full day off' : 'Not a full day off'}</p>
          <ul className="mt-2">
            {day.classes.map((c) => (
              <li key={c.start + c.subjectCode} className="border-t border-ink/15 py-2.5">
                <span className="flex justify-between gap-3 font-semibold"><span>{hhmm(c.start)} {name(c.subjectCode)}</span><span className={`shrink-0 ${c.decision === 'SKIP_OK' ? 'text-ink-green' : 'text-ink-red'}`}>{c.decision === 'SKIP_OK' ? 'Can skip' : 'Attend'}</span></span>
                <span className="text-sm text-ink-dim">{c.reason}</span>
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  )
}
