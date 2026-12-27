import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { checkScheme, getScheme, resetScheme, saveScheme } from '../../../api/endpoints'
import type { GradingScheme } from '../../../api/types'
import { Btn, ErrorBox, Label, Skeleton, Panel } from '../../../components/ui'

const POINTS: Record<string, number> = { O: 10, 'A+': 9, A: 8, 'B+': 7, B: 6, C: 5, P: 4 }
const ROUNDING: [GradingScheme['rounding'], string][] = [
  ['HALF_UP', 'Round to the nearest mark (.5 goes up)'], ['UP', 'Always round up'], ['DOWN', 'Always round down'], ['NONE', 'Keep the fraction (exact)'],
]
const cell = 'min-h-10 w-full rounded-sm border border-chalk/30 bg-board-dark/60 px-2 text-chalk focus:border-chalk-yellow focus:outline-none'
type Draft = Omit<GradingScheme, 'custom' | 'cieMax' | 'seeRawMax' | 'seeScaledMax' | 'minCie' | 'minSeeRaw' | 'minTotal' | 'bands'> & {
  cieMax: string; seeRawMax: string; seeScaledMax: string; minCie: string; minSeeRaw: string; minTotal: string
  bands: { grade: string; minTotal: string }[]
}

const toDraft = (s: GradingScheme): Draft => ({
  name: s.name, rounding: s.rounding, cieMax: String(s.cieMax), seeRawMax: String(s.seeRawMax), seeScaledMax: String(s.seeScaledMax),
  minCie: String(s.minCie), minSeeRaw: String(s.minSeeRaw), minTotal: String(s.minTotal),
  bands: s.bands.map((b) => ({ grade: b.grade, minTotal: String(b.minTotal) })),
})
const fromDraft = (d: Draft): GradingScheme => ({
  name: d.name, rounding: d.rounding, custom: true,
  cieMax: Number(d.cieMax), seeRawMax: Number(d.seeRawMax), seeScaledMax: Number(d.seeScaledMax),
  minCie: Number(d.minCie), minSeeRaw: Number(d.minSeeRaw), minTotal: Number(d.minTotal),
  bands: d.bands.map((b) => ({ grade: b.grade, minTotal: Number(b.minTotal), points: POINTS[b.grade] ?? 0 })),
})

/** The college's marks-to-grade rules. Editable, and checked against the student's own past results. */
export function SchemeEditor({ onChanged }: { onChanged: () => void }) {
  const qc = useQueryClient()
  const q = useQuery({ queryKey: ['scheme'], queryFn: getScheme })
  const [draft, setDraft] = useState<Draft | null>(null)
  useEffect(() => { if (q.data) setDraft(toDraft(q.data)) }, [q.data])
  const done = (s: GradingScheme) => { qc.setQueryData(['scheme'], s); setDraft(toDraft(s)); check.reset(); onChanged() }
  const save = useMutation({ mutationFn: (d: Draft) => saveScheme(fromDraft(d)), onSuccess: done })
  const reset = useMutation({ mutationFn: resetScheme, onSuccess: done })
  const check = useMutation({ mutationFn: checkScheme })

  if (q.isLoading || !draft) return <Skeleton what="your grading scheme" cards={2} />
  if (q.error) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  const set = (k: keyof Draft, v: string) => setDraft({ ...draft, [k]: v })
  const num = (k: 'cieMax' | 'seeRawMax' | 'seeScaledMax' | 'minCie' | 'minSeeRaw' | 'minTotal', label: string) => (
    <label className="font-hand">{label}<br />
      <input className={`${cell} w-28`} inputMode="numeric" value={draft[k]} onChange={(e) => set(k, e.target.value.replace(/\D/g, ''))} />
    </label>
  )
  const c = check.data

  return (
    <Panel>
      <details>
        <summary className="cursor-pointer">
          <span className="font-hand text-sm uppercase tracking-wider text-chalk-dim">Grading scheme (how marks become a grade)</span>
          <span className={`ml-3 font-hand text-sm ${q.data?.custom ? 'text-chalk-green' : 'text-chalk-yellow'}`}>
            {q.data?.custom ? 'saved by you' : 'typical scheme, not confirmed yet'}
          </span>
        </summary>
        <p className="mt-3 text-sm text-chalk-dim">
          Marks needed are only as right as these rules. Copy them from your college regulations, then press "Check against my past results".
        </p>
        <form className="mt-4 grid gap-4" onSubmit={(e) => { e.preventDefault(); save.mutate(draft) }}>
          <label className="font-hand">Name<br /><input className={`${cell} max-w-sm`} value={draft.name} maxLength={80} onChange={(e) => set('name', e.target.value)} /></label>
          <div className="flex flex-wrap gap-4">
            {num('cieMax', 'Internals (CIE) out of')}
            {num('seeRawMax', 'Exam (SEE) out of')}
            {num('seeScaledMax', 'Exam counts as')}
          </div>
          <div className="flex flex-wrap gap-4">
            {num('minCie', 'Minimum CIE to pass')}
            {num('minSeeRaw', 'Minimum SEE to pass')}
            {num('minTotal', 'Minimum total to pass')}
            <label className="font-hand">Exam marks scaled by<br />
              <select className={`${cell} w-72`} value={draft.rounding} onChange={(e) => set('rounding', e.target.value)}>
                {ROUNDING.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
              </select>
            </label>
          </div>
          <div>
            <Label>Grades (total = CIE + scaled exam)</Label>
            <table className="mt-2 w-full max-w-md border-collapse text-left text-sm">
              <thead className="font-hand text-chalk-dim"><tr><th className="py-1 font-normal">Grade</th><th className="py-1 font-normal">Starts at total</th><th className="py-1 font-normal">Points</th><th className="w-10" /></tr></thead>
              <tbody>
                {draft.bands.map((b, i) => (
                  <tr key={i} className="border-t border-chalk/10">
                    <td className="p-1">
                      <select aria-label={`Band ${i + 1} grade`} className={cell} value={b.grade}
                        onChange={(e) => setDraft({ ...draft, bands: draft.bands.map((x, j) => (j === i ? { ...x, grade: e.target.value } : x)) })}>
                        {Object.keys(POINTS).map((g) => <option key={g} value={g}>{g}</option>)}
                      </select>
                    </td>
                    <td className="p-1"><input aria-label={`Band ${i + 1} starts at`} className={cell} inputMode="numeric" value={b.minTotal}
                      onChange={(e) => setDraft({ ...draft, bands: draft.bands.map((x, j) => (j === i ? { ...x, minTotal: e.target.value.replace(/\D/g, '') } : x)) })} /></td>
                    <td className="p-1 text-chalk-dim">{POINTS[b.grade]}</td>
                    <td className="p-1 text-center"><button type="button" aria-label={`Remove ${b.grade}`} className="min-h-10 px-2 text-chalk-dim hover:text-chalk-red"
                      onClick={() => setDraft({ ...draft, bands: draft.bands.filter((_, j) => j !== i) })}>x</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Btn type="button" className="mt-2" onClick={() => setDraft({ ...draft, bands: [...draft.bands, { grade: Object.keys(POINTS).find((g) => !draft.bands.some((b) => b.grade === g)) ?? 'P', minTotal: '' }] })}>Add a grade</Btn>
          </div>
          {(save.error || reset.error) && <p className="text-chalk-red" role="alert">{(save.error ?? reset.error)!.message}</p>}
          <div className="flex flex-wrap gap-3">
            <Btn variant="main" type="submit" disabled={save.isPending}>{save.isPending ? 'Saving...' : 'Save my scheme'}</Btn>
            <Btn type="button" onClick={() => check.mutate()} disabled={check.isPending}>Check against my past results</Btn>
            {q.data?.custom && <Btn type="button" variant="quiet" onClick={() => reset.mutate()} disabled={reset.isPending}>Back to the typical scheme</Btn>}
          </div>
        </form>

        {check.error && <p className="mt-3 text-chalk-red" role="alert">{check.error.message}</p>}
        {c && (
          <div className="mt-4">
            {c.checked === 0 ? (
              <p className="font-hand text-lg text-chalk-dim">
                Nothing to check yet. Add finished semesters to your marks with the exam marks (see_raw) and the grade you got.{' '}
                <Link to="/app/data?photo=marks" className="text-chalk-yellow underline underline-offset-4">Add marks</Link>
              </p>
            ) : (
              <p className={`font-hand text-lg ${c.mismatches.length ? 'text-chalk-red' : 'text-chalk-green'}`}>
                {c.mismatches.length === 0
                  ? `All ${c.checked} of your past results match this scheme.${c.custom ? '' : ' Save it so your answers say "confirmed".'}`
                  : `${c.matched} of ${c.checked} past results match. Fix the rules (or the marks) before trusting the numbers.`}
              </p>
            )}
            {c.mismatches.map((m) => (
              <p key={`${m.semester}-${m.subjectCode}`} className="text-sm text-chalk-red">Sem {m.semester} {m.subjectCode} (CIE {m.cie}, exam {m.seeRaw}): {m.reason}</p>
            ))}
          </div>
        )}
      </details>
    </Panel>
  )
}
