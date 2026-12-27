import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getDeadlines, getExams, setDeadlineDone } from '../../api/endpoints'
import type { Deadline } from '../../api/types'
import { Arrive } from '../../components/motion'
import { EmptyData, ErrorBox, Skeleton, Title, fmtDate, hhmm } from '../../components/ui'

export default function WorkPage() {
  return (
    <div className="grid gap-10">
      <div><Title sub="Tick it off when it's done.">Work</Title><Deadlines /></div>
      <section><h2 className="mb-4 font-hand text-3xl font-bold">Exams</h2><Exams /></section>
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
  const open = q.data.filter((d) => !d.done)
  const groups: [string, Deadline[]][] = [
    ['Overdue', open.filter((d) => d.daysLeft < 0)], ['This week', open.filter((d) => d.daysLeft >= 0 && d.daysLeft <= 7)],
    ['Later', open.filter((d) => d.daysLeft > 7)], ['Done', q.data.filter((d) => d.done)],
  ]
  return (
    <div className="grid gap-7">
      {open.length === 0 && <p className="font-hand text-xl">Sab ho gaya. Nothing left to submit.</p>}
      {groups.filter(([, l]) => l.length).map(([name, list]) => (
        <section key={name}>
          <h2 className="mb-3 text-lg font-semibold text-chalk-dim">{name}</h2>
          <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            {list.map((d, i) => (
              <li key={d.id}><Arrive order={i} className="h-full">
                <label className={`ticket cursor-pointer ${d.done ? 'ticket-done' : d.daysLeft <= 2 ? 'ticket-now' : ''}`}>
                  <b className={`font-hand text-3xl leading-tight ${!d.done && d.daysLeft < 0 ? 'text-ink-red' : ''}`}>{d.done ? 'Done' : d.daysLeft < 0 ? 'Overdue' : d.daysLeft === 0 ? 'Today' : `${d.daysLeft} day${d.daysLeft === 1 ? '' : 's'}`}</b>
                  <span className={`mt-1 text-lg leading-snug font-semibold ${d.done ? 'line-through' : ''}`}>{d.title}</span>
                  <span className="text-sm text-ink-dim">{d.subjectCode ? `${d.subjectCode}, ` : ''}due {fmtDate(d.due)}</span>
                  <span className="mt-auto flex min-h-11 items-center gap-3 pt-3"><input type="checkbox" checked={d.done} onChange={(e) => done.mutate({ id: d.id, d: e.target.checked })} className="size-6 accent-[#35602b]" />{d.done ? 'Submitted' : 'Mark as done'}</span>
                </label>
              </Arrive></li>
            ))}
          </ul>
        </section>
      ))}
      {done.error && <p className="text-chalk-red" role="alert">{done.error.message}</p>}
    </div>
  )
}

function Exams() {
  const q = useQuery({ queryKey: ['exams'], queryFn: getExams })
  if (q.isLoading) return <Skeleton what="exams" cards={2} />
  if (q.error && !q.data) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  if (!q.data?.length) return <EmptyData what="exams" />
  return (
    <ul className="grid gap-4 lg:grid-cols-2">
      {q.data.map((e, i) => (
        <li key={e.id}><Arrive order={i} className="h-full">
          <div className="ticket hall-ticket flex-row! items-center justify-between gap-5">
            <div><b className="block font-hand text-2xl leading-tight">{e.name}</b><span className="text-ink-dim">{e.subjectCode}, {fmtDate(e.date)}{e.start ? `, ${hhmm(e.start)}` : ''}{e.room ? `, ${e.room}` : ''}</span></div>
            <b className={`shrink-0 text-right font-hand text-3xl leading-none ${e.daysLeft <= 7 ? 'text-ink-red' : ''}`}>{e.daysLeft === 0 ? 'Today' : <>{e.daysLeft}<span className="block text-base">day{e.daysLeft === 1 ? '' : 's'} left</span></>}</b>
          </div>
        </Arrive></li>
      ))}
    </ul>
  )
}
