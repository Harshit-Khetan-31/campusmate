import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { planDaysOff } from '../../api/endpoints'
import { useAuth } from '../../auth/useAuth'
import { Btn, ErrorBox, Label, MateSays, Panel, Title, fmtDate, hhmm } from '../../components/ui'

const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const addDays = (d: Date, n: number) => { const x = new Date(d); x.setDate(x.getDate() + n); return x }

export default function PlannerPage() {
  const { user } = useAuth()
  const clear = user?.clearPercent ?? null
  const [stayClear, setStayClear] = useState(true)
  const tomorrow = addDays(new Date(), 1)
  const [from, setFrom] = useState(iso(tomorrow))
  const [to, setTo] = useState(iso(addDays(tomorrow, 13)))
  const plan = useMutation({ mutationFn: () => planDaysOff(from, to, clear === null ? undefined : stayClear) })
  const preset = (days: number) => { setFrom(iso(tomorrow)); setTo(iso(addDays(tomorrow, days - 1))) }
  const r = plan.data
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
          <fieldset className="grid gap-1 font-hand text-lg">
            <legend className="text-chalk-dim">Plan to stay</legend>
            <label className="flex min-h-11 items-center gap-3"><input type="radio" name="stay" className="h-5 w-5 accent-[#F1C84B]" checked={stayClear} onChange={() => setStayClear(true)} />
              Clear: {clear}% or more in every subject (no condonation needed)</label>
            <label className="flex min-h-11 items-center gap-3"><input type="radio" name="stay" className="h-5 w-5 accent-[#F1C84B]" checked={!stayClear} onChange={() => setStayClear(false)} />
              Just at {user?.thresholdPercent}%: more days off, but below {clear}% you would have to apply for condonation</label>
          </fieldset>
        )}
        <div className="flex flex-wrap items-end gap-4">
          <label className="font-hand">From<br /><input type="date" className={field} value={from} onChange={(e) => setFrom(e.target.value)} /></label>
          <label className="font-hand">To<br /><input type="date" className={field} value={to} min={from} onChange={(e) => setTo(e.target.value)} /></label>
          <Btn variant="main" onClick={() => plan.mutate()} disabled={plan.isPending}>{plan.isPending ? 'Planning...' : 'Plan my days off'}</Btn>
        </div>
      </Panel>
      {plan.error && <ErrorBox error={plan.error} />}
      {r && (
        <>
          <MateSays mood={r.fullDaysOff.length ? 'chill' : 'nudge'}>
            {r.fullDaysOff.length
              ? <>You can take <span className="text-chalk-yellow">{r.fullDaysOff.map(fmtDate).join(', ')}</span> fully off.</>
              : 'No full day off fits in this range. Attend a bit more and check again.'}
          </MateSays>
          <details className="chalk-panel p-5" open={r.days.length <= 7}>
            <summary className="cursor-pointer font-hand text-lg">Day by day ({r.days.length} class days)</summary>
            <div className="mt-4 grid gap-4">
              {r.days.map((d) => (
                <div key={d.date}>
                  <div className={`font-chalk text-xl font-bold ${r.fullDaysOff.includes(d.date) ? 'text-chalk-green' : ''}`}>
                    {fmtDate(d.date)}{r.fullDaysOff.includes(d.date) ? ' · full day off' : ''}
                  </div>
                  <ul className="mt-1 grid gap-1">
                    {d.classes.map((c) => (
                      <li key={c.start + c.subjectCode} className="flex flex-wrap gap-x-3 text-sm">
                        <span className={`font-hand ${c.decision === 'SKIP_OK' ? 'text-chalk-green' : 'text-chalk-yellow'}`}>{c.decision === 'SKIP_OK' ? 'skip ok' : 'attend'}</span>
                        <span>{hhmm(c.start)} {c.subjectCode}</span>
                        <span className="text-chalk-dim">{c.reason}</span>
                      </li>
                    ))}
                  </ul>
                </div>
              ))}
            </div>
          </details>
          <Panel>
            <Label>Bunk budget per subject in this range</Label>
            <table className="mt-3 w-full text-left text-sm">
              <thead className="text-chalk-dim"><tr><th className="py-1 font-normal">Subject</th><th className="font-normal">Classes</th><th className="font-normal">Budget</th><th className="font-normal">Left after plan</th></tr></thead>
              <tbody>
                {r.perSubject.map((p) => (
                  <tr key={p.subjectCode} className="border-t chalk-line"><td className="py-1.5">{p.subjectCode}</td><td>{p.upcoming}</td><td>{p.skipBudget}</td><td>{p.remainingBudget}</td></tr>
                ))}
              </tbody>
            </table>
            <p className="mt-4 text-sm text-chalk-dim">Planned to keep every subject at {r.requiredPercent}% or more. {r.note}</p>
          </Panel>
        </>
      )}
    </div>
  )
}
