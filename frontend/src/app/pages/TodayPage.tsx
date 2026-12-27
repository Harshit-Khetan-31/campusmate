import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { checkin, getBrief, getDeadlines, getExams, getPending, getSummary, getToday } from '../../api/endpoints'
import type { CheckinStatus, PendingCheckin } from '../../api/types'
import { Btn, ErrorBox, Honesty, Label, MateSays, Panel, Skeleton, StatusTag, fmtDate, fmtPct, hhmm, statusText } from '../../components/ui'

/** Home: Mate's take, then classes to mark, next class, and three facts. Details stay folded. */
export default function TodayPage() {
  // The two heavy reads go first on their own; the light ones follow. On the small free server, six at once all slow each other down.
  const brief = useQuery({ queryKey: ['brief'], queryFn: getBrief })
  const summary = useQuery({ queryKey: ['summary'], queryFn: getSummary })
  const rest = summary.isSuccess && summary.isFetched // a saved answer does not count: the server may still be waking
  const pending = useQuery({ queryKey: ['pending'], queryFn: getPending, enabled: rest })
  const today = useQuery({ queryKey: ['today'], queryFn: getToday, enabled: rest })
  const deadlines = useQuery({ queryKey: ['deadlines', 14], queryFn: () => getDeadlines(14), enabled: rest })
  const exams = useQuery({ queryKey: ['exams'], queryFn: getExams, enabled: rest })

  if (summary.isLoading) return <Skeleton what="today" />
  if (summary.error && !summary.data) return <ErrorBox error={summary.error} retry={() => summary.refetch()} />

  const next = today.data?.classes.find((c) => c.nowOrNext === 'NOW') ?? today.data?.classes.find((c) => c.nowOrNext === 'NEXT')
  const lowest = [...(summary.data?.subjects ?? [])].filter((s) => s.percent !== null).sort((a, b) => (a.percent ?? 0) - (b.percent ?? 0))[0]
  const nextDeadline = deadlines.data?.find((d) => !d.done)
  const nextExam = exams.data?.[0]

  return (
    <div className="grid gap-6">
      {brief.isLoading && <MateSays><span className="animate-pulse text-chalk-dim motion-reduce:animate-none">Reading your board...</span></MateSays>}
      {brief.data && (
        <MateSays mood={brief.data.mood}>
          <span className="text-chalk-dim">{brief.data.greeting}</span> {brief.data.verdict}
        </MateSays>
      )}

      <div className="grid gap-4 md:grid-cols-2">
        {pending.data && pending.data.length > 0 ? <CheckinCard items={pending.data} /> : (
          <Panel>
            <Label>Check-in</Label>
            {pending.data ? <p className="mt-2 font-hand text-xl">All caught up. Every class so far is marked.</p>
              : <Waiting size="text-xl" text="Checking your classes..." failed={summary.isError} />}
          </Panel>
        )}
        <Panel>
          <Label>{next ? (next.nowOrNext === 'NOW' ? 'Happening now' : 'Next class') : 'Next class'}</Label>
          {next ? (
            <>
              <div className="chalk-rough mt-2 font-chalk text-3xl font-bold">{next.subjectName}</div>
              <p className="mt-1 text-chalk-dim">{hhmm(next.start)}-{hhmm(next.end)}{next.room ? ` · ${next.room}` : ''} · {next.kind.toLowerCase()}</p>
              {(() => {
                const s = summary.data?.subjects.find((x) => x.subjectCode === next.subjectCode)
                return s ? <p className={`mt-3 font-hand text-lg ${statusText(s.status)}`}>{fmtPct(s.percent)} · {s.canSkip > 0 ? `can bunk ${s.canSkip}` : s.status === 'DANGER' ? `attend next ${s.mustAttend}` : 'no bunks left'}</p> : null
              })()}
            </>
          ) : today.data ? <p className="mt-2 font-hand text-xl">No more classes today.</p>
            : <Waiting size="text-xl" text="Loading..." failed={summary.isError} />}
        </Panel>
      </div>

      <div className="grid gap-4 md:grid-cols-3">
        <Link to="/app/attendance" className="chalk-panel block p-5 hover:border-chalk-yellow">
          <Label>Lowest subject</Label>
          {lowest ? (
            <>
              <div className="mt-2 flex items-baseline gap-3"><span className="font-chalk text-4xl font-bold">{fmtPct(lowest.percent)}</span><StatusTag status={lowest.status} /></div>
              <p className="mt-1 text-chalk-dim">{lowest.subjectName}{lowest.status === 'DANGER' ? ` · attend next ${lowest.mustAttend}` : ''}</p>
            </>
          ) : <p className="mt-2 font-hand">No attendance yet</p>}
        </Link>
        <Link to="/app/work" className="chalk-panel block p-5 hover:border-chalk-yellow">
          <Label>Next deadline</Label>
          {nextDeadline ? (
            <>
              <div className="mt-2 font-chalk text-4xl font-bold">{nextDeadline.daysLeft < 0 ? 'Overdue' : nextDeadline.daysLeft === 0 ? 'Today' : `${nextDeadline.daysLeft} days`}</div>
              <p className="mt-1 text-chalk-dim">{nextDeadline.title} · {fmtDate(nextDeadline.due)}</p>
            </>
          ) : deadlines.data ? <p className="mt-2 font-hand text-lg">Nothing due in 2 weeks</p>
            : <Waiting size="text-lg" text="Loading..." failed={summary.isError} />}
        </Link>
        <Link to="/app/work" className="chalk-panel block p-5 hover:border-chalk-yellow">
          <Label>Next exam</Label>
          {nextExam ? (
            <>
              <div className="mt-2 font-chalk text-4xl font-bold">{nextExam.daysLeft} days</div>
              <p className="mt-1 text-chalk-dim">{nextExam.name} · {fmtDate(nextExam.date)}{nextExam.room ? ` · ${nextExam.room}` : ''}</p>
            </>
          ) : exams.data ? <p className="mt-2 font-hand text-lg">No exams added</p>
            : <Waiting size="text-lg" text="Loading..." failed={summary.isError} />}
        </Link>
      </div>

      {today.data && today.data.classes.length > 0 && (
        <details className="chalk-panel p-5">
          <summary className="cursor-pointer font-hand text-lg">Today's classes ({today.data.classes.length})</summary>
          <ul className="mt-3 grid gap-2">
            {today.data.classes.map((c) => (
              <li key={c.start + c.subjectCode} className={`flex justify-between gap-4 ${c.nowOrNext === 'DONE' ? 'text-chalk-dim line-through decoration-1' : ''}`}>
                <span>{hhmm(c.start)}-{hhmm(c.end)} · {c.subjectName}</span>
                <span className="font-hand text-chalk-dim">{c.room ?? ''} {c.nowOrNext === 'NOW' ? '· now' : c.nowOrNext === 'NEXT' ? '· next' : ''}</span>
              </li>
            ))}
          </ul>
        </details>
      )}
      <Honesty asOf={summary.data?.asOf} />
    </div>
  )
}

/** A card still waiting for its answer; it says so plainly when the server could not be reached. */
function Waiting({ size, text, failed }: { size: 'text-lg' | 'text-xl'; text: string; failed: boolean }) {
  return <p className={`mt-2 font-hand ${size} text-chalk-dim ${failed ? '' : 'animate-pulse motion-reduce:animate-none'}`}>{failed ? 'Not available right now' : text}</p>
}

function CheckinCard({ items }: { items: PendingCheckin[] }) {
  const qc = useQueryClient()
  const first = items[0]
  const mark = useMutation({
    mutationFn: (status: CheckinStatus) => checkin([{ date: first.date, start: first.start, subjectCode: first.subjectCode, status }]),
    onSuccess: () => qc.invalidateQueries(),
  })
  return (
    <section className="chalk-panel border-chalk-yellow/70 p-5 md:p-6">
      <Label>Check-in · {items.length} class{items.length === 1 ? '' : 'es'} to mark</Label>
      <div className="chalk-rough mt-2 font-chalk text-3xl font-bold">{first.subjectName}</div>
      <p className="mt-1 text-chalk-dim">{fmtDate(first.date)} · {hhmm(first.start)}-{hhmm(first.end)}. Did you go?</p>
      <div className="mt-4 flex flex-wrap gap-2">
        <Btn variant="main" disabled={mark.isPending} onClick={() => mark.mutate('WENT')}>Went</Btn>
        <Btn disabled={mark.isPending} onClick={() => mark.mutate('BUNKED')}>Bunked</Btn>
        <Btn disabled={mark.isPending} onClick={() => mark.mutate('CANCELLED')}>Cancelled</Btn>
      </div>
      {mark.error && <p className="mt-2 text-sm text-chalk-red" role="alert">{mark.error.message}</p>}
    </section>
  )
}
