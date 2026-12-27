import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { getMarks, marksPlan } from '../../../api/endpoints'
import type { MarksPlan, PlannedSubject } from '../../../api/types'
import { Btn, ErrorBox, Label, Skeleton, MateSays, Panel } from '../../../components/ui'
import { field } from './DegreePlanner'
import { f2 } from './Overview'

function ExamCell({ s, seeMax }: { s: PlannedSubject; seeMax: number }) {
  switch (s.status) {
    case 'DONE': return <span className="text-chalk-dim">Result in: {s.grade}</span>
    case 'PASS_FAIL': return <span className="text-chalk-dim">Pass/fail course, not in GPA</span>
    case 'CANNOT_PASS': return <span className="text-chalk-red">Internals below the minimum: not allowed to write the exam</span>
    case 'NOT_REACHABLE': return <span className="text-chalk-red">Out of reach</span>
    case 'ALREADY_SAFE': return <span className="text-chalk-green">Already safe (0 / {seeMax})</span>
    default: return <span className="font-chalk text-2xl font-bold">{s.seeNeeded}<span className="font-hand text-base text-chalk-dim"> / {seeMax}</span></span>
  }
}

/** This semester's marks: what to score in each exam to reach a target. Java works it out; this only shows it. */
export function MarksPlanner() {
  const marks = useQuery({ queryKey: ['marks'], queryFn: getMarks })
  const [semester, setSemester] = useState<number | null>(null)
  const [kind, setKind] = useState<'targetCgpa' | 'targetSgpa'>('targetCgpa')
  const [target, setTarget] = useState('8.5')
  const [chosen, setChosen] = useState<Record<string, string>>({})
  const plan = useMutation({
    mutationFn: (c: Record<string, string>) => marksPlan({ semester: sem ?? undefined, [kind]: Number(target), chosen: c }),
  })
  const sem = semester ?? marks.data?.latestSemester ?? null

  if (marks.isLoading) return <Skeleton what="your marks" cards={2} />
  if (marks.error) return <ErrorBox error={marks.error} retry={() => marks.refetch()} />
  const m = marks.data!
  if (m.semesters.length === 0) {
    return (
      <Panel>
        <Label>Marks needed this semester</Label>
        <p className="mt-2 font-hand text-xl">Add your internal marks (CIE) and I'll tell you exactly how many marks you need in each exam for the CGPA you want.</p>
        <p className="mt-2 text-sm text-chalk-dim">Use the "marks" template: semester, subject_code, credits, cie_obtained, cie_max. Add see_raw and grade for finished semesters so you can check the grading scheme below.</p>
        <Link to="/app/data?photo=marks" className="mt-3 inline-block font-ui font-semibold text-chalk-yellow underline underline-offset-4">Add marks</Link>
      </Panel>
    )
  }
  const bad = Number.isNaN(Number(target)) || target.trim() === ''
  const run = (c: Record<string, string>) => { setChosen(c); plan.mutate(c) }
  const p: MarksPlan | undefined = plan.data

  return (
    <Panel>
      <Label>Marks needed this semester</Label>
      <form className="mt-3 flex flex-wrap items-end gap-4" onSubmit={(e) => { e.preventDefault(); if (!bad) run({}) }}>
        {m.semesters.length > 1 && (
          <label className="font-hand">Semester<br />
            <select className={`${field} w-28`} value={sem ?? ''} onChange={(e) => { setSemester(Number(e.target.value)); setChosen({}); plan.reset() }}>
              {m.semesters.map((s) => <option key={s.sem} value={s.sem}>Sem {s.sem}</option>)}
            </select>
          </label>
        )}
        <label className="font-hand">Target<br />
          <select className={`${field} w-32`} value={kind} onChange={(e) => { setKind(e.target.value as typeof kind); plan.reset() }}>
            <option value="targetCgpa">CGPA</option>
            <option value="targetSgpa">SGPA</option>
          </select>
        </label>
        <label className="font-hand">I want<br />
          <input className={field} inputMode="decimal" value={target} onChange={(e) => setTarget(e.target.value)} />
        </label>
        <Btn variant="main" type="submit" disabled={plan.isPending || bad}>Work out my marks</Btn>
      </form>
      {plan.error && <p className="mt-3 text-chalk-red" role="alert">{plan.error.message}</p>}

      {p && (
        <div className="mt-5 grid gap-4">
          <MateSays mood={p.status === 'NOT_REACHABLE' ? 'honest' : 'motivate'}>
            {p.status === 'NOTHING_TO_PLAN' ? 'There are no credit courses in these marks, so nothing to plan.'
              : p.status === 'NOT_REACHABLE' ? `Straight talk: that target is out of reach this sem. The best SGPA you can get is ${f2(p.maxSgpa)}${p.maxCgpa === null ? '' : `, which makes your CGPA ${f2(p.maxCgpa)}`}.`
              : p.status === 'SECURED' ? 'Just passing every subject already keeps you on target. These are the marks to pass.'
              : `You need ${f2(p.requiredSgpa)} SGPA this sem. The grades below need the fewest exam marks in total, about ${p.avgSeePercent}% on average.`}
          </MateSays>
          <div className="overflow-x-auto rounded-sm border border-chalk/20">
            <table className="w-full min-w-[34rem] border-collapse text-left text-sm">
              <thead className="bg-board-dark font-hand text-chalk-dim">
                <tr><th className="px-3 py-2 font-normal">Subject</th><th className="px-3 py-2 font-normal">Credits</th>
                  <th className="px-3 py-2 font-normal">Internals</th><th className="px-3 py-2 font-normal">Aim for</th>
                  <th className="px-3 py-2 font-normal">Exam marks needed</th></tr>
              </thead>
              <tbody>
                {p.subjects.map((s) => (
                  <tr key={s.code} className="border-t border-chalk/10 align-middle">
                    <td className="px-3 py-2"><div className="font-semibold">{s.name ?? s.code}</div>{s.name && <div className="text-chalk-dim">{s.code}</div>}</td>
                    <td className="px-3 py-2">{s.credits}</td>
                    <td className="px-3 py-2">{s.cie} / {s.cieMax}</td>
                    <td className="px-3 py-2">
                      {s.passFailOnly || s.finalResult || s.cannotPass ? <span className="text-chalk-dim">-</span> : (
                        <select aria-label={`Grade to aim for in ${s.name ?? s.code}`} disabled={plan.isPending}
                          className="min-h-10 rounded-sm border border-chalk/40 bg-board-dark px-2 text-chalk focus:border-chalk-yellow focus:outline-none"
                          value={s.chosen ? (s.grade ?? '') : ''}
                          onChange={(e) => { const next = { ...chosen }; if (e.target.value) next[s.code] = e.target.value; else delete next[s.code]; run(next) }}>
                          <option value="">Best fit ({s.grade})</option>
                          {s.ladder.filter((l) => l.status !== 'NOT_REACHABLE').map((l) => <option key={l.grade} value={l.grade}>{l.grade}</option>)}
                        </select>
                      )}
                    </td>
                    <td className="px-3 py-2"><ExamCell s={s} seeMax={p.seeMax} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {p.status !== 'NOTHING_TO_PLAN' && (
            <p className="font-hand text-lg">With these grades: SGPA <span className="text-chalk-yellow">{f2(p.plannedSgpa)}</span>
              {p.projectedCgpa !== null && <>, CGPA <span className="text-chalk-yellow">{f2(p.projectedCgpa)}</span></>}.</p>
          )}
          <p className="text-sm text-chalk-dim">
            An estimate from the grading scheme "{p.schemeName}"{p.schemeConfirmed ? '' : ', which is the typical one and not yet confirmed by you (check it below)'}.
            Based on your imported marks. Confirm with your department.
          </p>
        </div>
      )}
    </Panel>
  )
}
