import { Link } from 'react-router-dom'
import { Bar, CartesianGrid, ComposedChart, Cell, LabelList, Line, ResponsiveContainer, XAxis, YAxis } from 'recharts'
import type { Gpa, GpaSemester } from '../../../api/types'
import { Label, Panel } from '../../../components/ui'

export const f2 = (n: number | null | undefined) => (n === null || n === undefined ? '-' : n.toFixed(2))

function Change({ value }: { value: number | null }) {
  if (value === null) return <span className="text-chalk-dim">needs two semesters</span>
  if (value === 0) return <span>same as the sem before</span>
  const up = value > 0
  return <span className={up ? 'text-chalk-green' : 'text-chalk-red'}>{up ? 'up' : 'down'} {Math.abs(value).toFixed(2)} from the sem before</span>
}

function SemesterCard({ s, open }: { s: GpaSemester; open: boolean }) {
  return (
    <details open={open} className="chalk-panel p-4">
      <summary className="flex cursor-pointer flex-wrap items-baseline justify-between gap-2 font-hand text-xl">
        <span className="font-chalk text-2xl font-bold">Sem {s.sem}</span>
        <span className="text-chalk-dim">
          {s.sgpa === null ? 'no graded courses' : <>SGPA <span className="text-chalk">{f2(s.sgpa)}</span> · CGPA after <span className="text-chalk">{f2(s.cgpaAfter)}</span></>}
        </span>
      </summary>
      {s.subjects.length > 0 && (
        <table className="mt-3 w-full border-collapse text-left text-sm">
          <thead>
            <tr className="font-hand text-chalk-dim">
              <th className="py-1 font-normal">Course</th><th className="py-1 font-normal">Credits</th>
              <th className="py-1 font-normal">Grade</th><th className="py-1 text-right font-normal">Points</th>
            </tr>
          </thead>
          <tbody>
            {s.subjects.map((x) => (
              <tr key={x.code} className="border-t border-chalk/10">
                <td className="py-1.5 pr-2">{x.code}</td><td className="py-1.5">{x.credits}</td>
                <td className="py-1.5 font-semibold">{x.grade}</td><td className="py-1.5 text-right">{x.points}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      {s.nonCredit.length > 0 && (
        <div className="mt-3 border-t border-chalk/10 pt-2 text-sm text-chalk-dim">
          <p className="font-hand">Pass/fail courses, not counted in GPA</p>
          {s.nonCredit.map((x) => <p key={x.code}>{x.code}: <span className="text-chalk">{x.grade === 'PP' ? 'Passed (PP)' : x.grade === 'NP' ? 'Not passed (NP)' : x.grade}</span></p>)}
        </div>
      )}
    </details>
  )
}

/** CGPA, the SGPA/CGPA trend and one grade card per semester. Every number comes from the backend. */
export function Overview({ g }: { g: Gpa }) {
  const scored = g.semesters.filter((s) => s.sgpa !== null)
  const data = scored.map((s) => ({ sem: s.sem, sgpa: s.sgpa as number, cgpa: s.cgpaAfter as number }))
  const last = g.semesters[g.semesters.length - 1]
  return (
    <>
      <div className="grid gap-4 md:grid-cols-[minmax(0,1fr)_minmax(0,2fr)]">
        <Panel>
          <Label>CGPA</Label>
          <div className="chalk-rough font-chalk text-7xl font-bold">{f2(g.cgpa)}</div>
          <dl className="mt-3 grid gap-1 font-hand text-lg">
            <div>{g.totalCredits} credits so far</div>
            {g.best && <div>Best sem: Sem {g.best.sem} <span className="text-chalk-dim">(SGPA {f2(g.best.sgpa)})</span></div>}
            <div>Last sem: <Change value={g.latestChange} /></div>
          </dl>
        </Panel>
        <Panel>
          <Label>SGPA by semester, with your CGPA so far</Label>
          <div className="mt-2 h-56" role="img"
            aria-label={`SGPA and running CGPA by semester: ${data.map((d) => `semester ${d.sem}, SGPA ${d.sgpa}, CGPA ${d.cgpa}`).join('; ')}`}>
            <ResponsiveContainer width="100%" height="100%">
              <ComposedChart data={data} margin={{ top: 24, right: 12, left: -24, bottom: 0 }}>
                <CartesianGrid stroke="#EDE6D3" strokeOpacity={0.08} vertical={false} />
                <XAxis dataKey="sem" tickFormatter={(s) => `Sem ${s}`} stroke="#B9B3A2" tickLine={false} />
                <YAxis domain={[0, 10]} ticks={[0, 5, 10]} stroke="#B9B3A2" tickLine={false} />
                <Bar dataKey="sgpa" radius={[3, 3, 0, 0]} maxBarSize={72}>
                  {data.map((s, i) => <Cell key={s.sem} fill={i === data.length - 1 ? '#F1C84B' : '#EDE6D3'} fillOpacity={0.85} />)}
                  <LabelList dataKey="sgpa" position="top" fill="#EDE6D3" formatter={(v) => Number(v).toFixed(2)} />
                </Bar>
                <Line type="monotone" dataKey="cgpa" stroke="#A8D08D" strokeWidth={2.5} dot={{ r: 4, fill: '#A8D08D', stroke: '#162A21' }} isAnimationActive={false} />
              </ComposedChart>
            </ResponsiveContainer>
          </div>
          <p className="mt-1 text-sm text-chalk-dim">Bars are each semester's SGPA. The green line is your CGPA after that semester.</p>
        </Panel>
      </div>

      <section>
        <div className="mb-3 flex flex-wrap items-baseline justify-between gap-3">
          <h2 className="font-chalk text-2xl font-bold">Semester by semester</h2>
          <Link to="/app/data?photo=grades" className="font-ui font-semibold text-chalk-yellow underline underline-offset-4">
            Add semester {(last?.sem ?? 0) + 1} grade card
          </Link>
        </div>
        <div className="grid items-start gap-3 md:grid-cols-2">
          {g.semesters.map((s) => <SemesterCard key={s.sem} s={s} open={s === last} />)}
        </div>
        <p className="mt-2 text-sm text-chalk-dim">Adding a grade card replaces only the semesters in it. Your other semesters stay as they are.</p>
      </section>
    </>
  )
}
