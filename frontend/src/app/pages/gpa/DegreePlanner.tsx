import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { degreePlan, saveGpaSettings } from '../../../api/endpoints'
import type { Gpa } from '../../../api/types'
import { Btn, Label, MateSays, Panel } from '../../../components/ui'
import { f2 } from './Overview'

export const field = 'min-h-11 w-24 rounded-sm border-2 border-chalk/40 bg-board-dark/60 px-3 text-chalk focus:border-chalk-yellow focus:outline-none'

/** What to score over the rest of the degree: one required SGPA, the limits, and the CGPA path. */
export function DegreePlanner({ g }: { g: Gpa }) {
  const qc = useQueryClient()
  const [target, setTarget] = useState('8.5')
  const [total, setTotal] = useState(String(g.settings.totalSemesters))
  const [credits, setCredits] = useState(g.settings.plannedCredits === null ? '' : String(g.settings.plannedCredits))
  const plan = useMutation({ mutationFn: () => degreePlan(Number(target)) })
  const save = useMutation({
    mutationFn: () => saveGpaSettings(Number(total), credits === '' ? null : Number(credits)),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['gpa'] }); if (plan.data) plan.mutate() },
  })
  const bad = Number.isNaN(Number(target)) || target.trim() === ''
  const d = plan.data

  return (
    <Panel>
      <Label>Target for the rest of your degree</Label>
      <form className="mt-3 flex flex-wrap items-end gap-4" onSubmit={(e) => { e.preventDefault(); if (!bad) plan.mutate() }}>
        <label className="font-hand">CGPA I want at the end<br />
          <input className={field} inputMode="decimal" value={target} onChange={(e) => setTarget(e.target.value)} />
        </label>
        <Btn variant="main" type="submit" disabled={plan.isPending || bad}>Work it out</Btn>
      </form>
      {plan.error && <p className="mt-3 text-chalk-red" role="alert">{plan.error.message}</p>}

      {d && (
        <div className="mt-5 grid gap-4">
          <MateSays mood={d.status === 'NOT_REACHABLE' ? 'honest' : 'motivate'}>
            {d.status === 'SECURED'
              ? `You've already locked in ${d.targetCgpa}. Even just passing the rest keeps you there.`
              : d.status === 'NOT_REACHABLE'
                ? `Straight talk: ${d.targetCgpa} is out of reach now. Even straight O's from here end at ${f2(d.maxCgpa)}.`
                : `Average ${f2(d.requiredSgpa)} SGPA over the ${d.semesters.length} semester${d.semesters.length === 1 ? '' : 's'} you have left gets you to ${d.targetCgpa}.`}
          </MateSays>
          <div className="grid gap-3 sm:grid-cols-3">
            <div className="chalk-panel p-3"><Label>Best you can still reach</Label><div className="font-chalk text-3xl font-bold">{f2(d.maxCgpa)}</div><p className="text-sm text-chalk-dim">straight O's from here</p></div>
            <div className="chalk-panel p-3"><Label>If you only just pass</Label><div className="font-chalk text-3xl font-bold">{f2(d.minPassCgpa)}</div><p className="text-sm text-chalk-dim">lowest passing grade everywhere</p></div>
            <div className="chalk-panel p-3"><Label>All in sem {d.nextSem.sem}</Label><div className="font-chalk text-3xl font-bold">{f2(d.nextSem.requiredSgpa)}</div>
              <p className={`text-sm ${d.nextSem.reachable ? 'text-chalk-dim' : 'text-chalk-red'}`}>{d.nextSem.reachable ? 'SGPA needed if you do it in one sem' : 'above 10, not possible in one sem'}</p></div>
          </div>
          <div>
            <Label>Semester by semester at that SGPA</Label>
            <ul className="mt-2 flex flex-wrap gap-3">
              {d.semesters.map((s) => (
                <li key={s.sem} className="chalk-panel min-w-36 p-3">
                  <div className="font-chalk text-xl font-bold">Sem {s.sem}</div>
                  <div className="font-hand">need {d.status === 'SECURED' ? 'any pass' : `${f2(s.requiredSgpa)} or more`}</div>
                  <div className="text-sm text-chalk-dim">{s.credits} credits, CGPA then {f2(s.projectedCgpa)}</div>
                </li>
              ))}
            </ul>
          </div>
        </div>
      )}

      <details className="mt-5">
        <summary className="cursor-pointer font-hand text-lg text-chalk-dim">Planning settings</summary>
        <form className="mt-3 flex flex-wrap items-end gap-4" onSubmit={(e) => { e.preventDefault(); save.mutate() }}>
          <label className="font-hand">Semesters in my degree<br />
            <input className={field} inputMode="numeric" value={total} onChange={(e) => setTotal(e.target.value.replace(/\D/g, ''))} />
          </label>
          <label className="font-hand">Credits per semester<br />
            <input className={field} inputMode="numeric" placeholder="average" value={credits} onChange={(e) => setCredits(e.target.value.replace(/\D/g, ''))} />
          </label>
          <Btn type="submit" disabled={save.isPending || total === ''}>Save</Btn>
        </form>
        <p className="mt-2 text-sm text-chalk-dim">Leave credits empty to use the average of your semesters so far{d ? ` (now ${d.plannedCredits})` : ''}.</p>
        {save.error && <p className="mt-2 text-chalk-red" role="alert">{save.error.message}</p>}
      </details>
      <p className="mt-4 text-sm text-chalk-dim">A planning estimate: it assumes the credits above for every remaining semester and a 10-point scale.</p>
    </Panel>
  )
}
