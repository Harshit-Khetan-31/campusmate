import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Bar, BarChart, Cell, LabelList, ResponsiveContainer, XAxis, YAxis } from 'recharts'
import { getGpa, gpaTarget } from '../../api/endpoints'
import { Btn, EmptyData, ErrorBox, Label, Loading, MateSays, Panel, Title } from '../../components/ui'

export default function GpaPage() {
  const q = useQuery({ queryKey: ['gpa'], queryFn: getGpa })
  const [target, setTarget] = useState('8.5')
  const [credits, setCredits] = useState('20')
  const t = useMutation({ mutationFn: () => gpaTarget(Number(target), Number(credits)) })
  if (q.isLoading) return <Loading what="your grades" />
  if (q.error) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  const g = q.data!
  if (g.cgpa === null) return <EmptyData what="grade card" />
  const field = 'min-h-11 w-24 rounded-sm border-2 border-chalk/40 bg-board-dark/60 px-3 text-chalk focus:border-chalk-yellow focus:outline-none'

  return (
    <div className="grid gap-6">
      <Title sub={`${g.totalCredits} credits so far, on a 10-point scale.`}>GPA</Title>
      <div className="grid gap-4 md:grid-cols-[minmax(0,1fr)_minmax(0,2fr)]">
        <Panel>
          <Label>CGPA</Label>
          <div className="chalk-rough font-chalk text-7xl font-bold">{g.cgpa}</div>
        </Panel>
        <Panel>
          <Label>SGPA by semester</Label>
          <div className="mt-2 h-48" role="img" aria-label={`SGPA by semester: ${g.semesters.map((s) => `semester ${s.sem} ${s.sgpa}`).join(', ')}`}>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={g.semesters} margin={{ top: 24, right: 8, left: -24, bottom: 0 }}>
                <XAxis dataKey="sem" tickFormatter={(s) => `Sem ${s}`} stroke="#B9B3A2" tickLine={false} />
                <YAxis domain={[0, 10]} stroke="#B9B3A2" tickLine={false} />
                <Bar dataKey="sgpa" radius={[3, 3, 0, 0]}>
                  {g.semesters.map((s, i) => <Cell key={s.sem} fill={i === g.semesters.length - 1 ? '#F1C84B' : '#EDE6D3'} fillOpacity={0.85} />)}
                  <LabelList dataKey="sgpa" position="top" fill="#EDE6D3" />
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Panel>
      </div>
      <Panel>
        <Label>Target calculator</Label>
        <form className="mt-3 flex flex-wrap items-end gap-4" onSubmit={(e) => { e.preventDefault(); t.mutate() }}>
          <label className="font-hand">CGPA I want<br /><input className={field} inputMode="decimal" value={target} onChange={(e) => setTarget(e.target.value)} /></label>
          <label className="font-hand">Next sem credits<br /><input className={field} inputMode="numeric" value={credits} onChange={(e) => setCredits(e.target.value.replace(/\D/g, ''))} /></label>
          <Btn variant="main" type="submit" disabled={t.isPending}>Work it out</Btn>
        </form>
        {t.error && <p className="mt-3 text-chalk-red">{t.error.message}</p>}
        {t.data && (
          <div className="mt-5">
            <MateSays mood={t.data.reachable ? 'motivate' : 'honest'}>
              {!t.data.reachable
                ? `That needs ${t.data.requiredSgpa} SGPA next sem, which is above 10. Aim for it over two sems instead.`
                : t.data.requiredSgpa <= 0
                  ? `You've already locked in ${target}. Don't relax too much though.`
                  : `You need ${t.data.requiredSgpa} SGPA next sem to reach ${target}. Doable, bhai.`}
            </MateSays>
          </div>
        )}
      </Panel>
    </div>
  )
}
