import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { getDeadlines, getExams, setDeadlineDone } from '../../api/endpoints'
import { EmptyData, ErrorBox, Skeleton, Panel, Title, fmtDate, hhmm } from '../../components/ui'

export default function WorkPage() {
  const [tab, setTab] = useState<'deadlines' | 'exams'>('deadlines')
  const tabCls = (t: string) => `min-h-11 px-4 font-hand text-xl ${tab === t ? 'border-b-2 border-chalk-yellow text-chalk-yellow' : 'text-chalk-dim'}`
  return (
    <div className="grid gap-6">
      <Title sub="What's due and what's coming.">Work</Title>
      <div role="tablist" className="flex gap-2 border-b chalk-line">
        <button role="tab" aria-selected={tab === 'deadlines'} className={tabCls('deadlines')} onClick={() => setTab('deadlines')}>Deadlines</button>
        <button role="tab" aria-selected={tab === 'exams'} className={tabCls('exams')} onClick={() => setTab('exams')}>Exams</button>
      </div>
      {tab === 'deadlines' ? <Deadlines /> : <Exams />}
    </div>
  )
}

function Deadlines() {
  const qc = useQueryClient()
  const q = useQuery({ queryKey: ['deadlines', 0], queryFn: () => getDeadlines(0) })
  const done = useMutation({ mutationFn: ({ id, d }: { id: number; d: boolean }) => setDeadlineDone(id, d), onSuccess: () => qc.invalidateQueries({ queryKey: ['deadlines'] }) })
  if (q.isLoading) return <Skeleton what="deadlines" cards={2} />
  if (q.error && !q.data) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  if (!q.data?.length) return <EmptyData what="deadlines" />
  return (
    <ul className="grid gap-3">
      {q.data.map((d) => (
        <li key={d.id}>
          <label className={`chalk-panel flex cursor-pointer items-center gap-4 p-4 ${d.done ? 'opacity-60' : ''}`}>
            <input type="checkbox" checked={d.done} onChange={(e) => done.mutate({ id: d.id, d: e.target.checked })} className="h-6 w-6 accent-[#A8D08D]" />
            <span className="flex-1">
              <span className={`block font-hand text-xl ${d.done ? 'line-through' : ''}`}>{d.title}</span>
              <span className="text-sm text-chalk-dim">{d.subjectCode ?? 'General'} · due {fmtDate(d.due)}</span>
            </span>
            <span className={`font-chalk text-2xl font-bold ${d.done ? '' : d.daysLeft <= 2 ? 'text-chalk-red' : d.daysLeft <= 7 ? 'text-chalk-yellow' : ''}`}>
              {d.done ? 'done' : d.daysLeft < 0 ? 'overdue' : d.daysLeft === 0 ? 'today' : `${d.daysLeft}d`}
            </span>
          </label>
        </li>
      ))}
    </ul>
  )
}

function Exams() {
  const q = useQuery({ queryKey: ['exams'], queryFn: getExams })
  if (q.isLoading) return <Skeleton what="exams" cards={2} />
  if (q.error && !q.data) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  if (!q.data?.length) return <EmptyData what="exams" />
  return (
    <div className="grid gap-4 md:grid-cols-2">
      {q.data.map((e) => (
        <Panel key={e.id}>
          <div className="font-hand text-lg text-chalk-dim">{e.subjectCode}</div>
          <div className="font-chalk text-2xl font-bold">{e.name}</div>
          <div className="mt-3 flex items-baseline justify-between">
            <span className="text-chalk-dim">{fmtDate(e.date)}{e.start ? ` · ${hhmm(e.start)}` : ''}{e.room ? ` · ${e.room}` : ''}</span>
            <span className="chalk-rough font-chalk text-4xl font-bold">{e.daysLeft}<span className="text-lg"> days</span></span>
          </div>
        </Panel>
      ))}
    </div>
  )
}
