import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence } from 'motion/react'
import * as m from 'motion/react-m'
import type { CSSProperties, ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { checkin, getBrief, getDeadlines, getExams, getPending, getRecentCheckins, getSummary, getToday, getWeek, undoCheckin } from '../../api/endpoints'
import type { AttendanceSummary, CheckinStatus, ClassItem, PendingCheckin, SubjectAttendance, Today, Week } from '../../api/types'
import { byRisk, shortAdvice, subjectTone } from '../../components/attendance'
import { Icon } from '../../components/icons'
import { Arrive } from '../../components/motion'
import { Ring } from '../../components/Ring'
import { useToast } from '../../components/Toast'
import { Btn, ErrorBox, Honesty, Label, MateSays, Skeleton, fmtDate, fmtPct, hhmm } from '../../components/ui'

/** Home: Mate's take, classes to mark, every subject at a glance, then the day on paper and the notes stuck next to it. */
export default function TodayPage() {
  // The two heavy reads go first on their own; the light ones follow. On the small free server, six at once all slow each other down.
  const brief = useQuery({ queryKey: ['brief'], queryFn: getBrief })
  const summary = useQuery({ queryKey: ['summary'], queryFn: getSummary })
  const rest = summary.isSuccess && summary.isFetched // a saved answer does not count: the server may still be waking
  const pending = useQuery({ queryKey: ['pending'], queryFn: getPending, enabled: rest })
  const today = useQuery({ queryKey: ['today'], queryFn: getToday, enabled: rest })
  const deadlines = useQuery({ queryKey: ['deadlines', 14], queryFn: () => getDeadlines(14), enabled: rest })
  const exams = useQuery({ queryKey: ['exams'], queryFn: getExams, enabled: rest })
  // Only when nothing is left today: then the paper shows the next day that has classes.
  const dayOver = !!today.data && today.data.classes.every((c) => c.nowOrNext === 'DONE')
  const week = useQuery({ queryKey: ['week'], queryFn: getWeek, enabled: dayOver })

  if (summary.isLoading) return <Skeleton what="today" />
  if (summary.error && !summary.data) return <ErrorBox error={summary.error} retry={() => summary.refetch()} />

  const s = summary.data!
  const nextDeadline = deadlines.data?.find((d) => !d.done)
  const nextExam = exams.data?.[0]
  const waiting = summary.isError ? 'Not available right now' : 'Loading...'

  return (
    <div className="grid gap-7">
      {brief.isLoading && <MateSays><span className="animate-pulse text-chalk-dim motion-reduce:animate-none">Reading your board...</span></MateSays>}
      {brief.data && (
        <MateSays mood={brief.data.mood}>
          <span className="text-chalk-dim">{brief.data.greeting}</span> {brief.data.verdict}
        </MateSays>
      )}

      {pending.data && pending.data.length > 0 && <Checkin items={pending.data} subjects={s.subjects} />}
      {s.subjects.length > 0 && <Arrive order={1}><SafetyBoard s={s} /></Arrive>}

      <div className="grid items-start gap-7 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <Arrive order={2}>
          <DayPaper today={today.data} week={dayOver ? week.data : undefined} subjects={s.subjects} waiting={waiting} />
        </Arrive>
        <div className="grid gap-8 pt-2 sm:grid-cols-2 lg:grid-cols-1">
          <Arrive order={3}>
            <Note label="Next deadline" color="var(--color-note)" tilt={-1.2}
              big={nextDeadline ? (nextDeadline.daysLeft < 0 ? 'Overdue' : nextDeadline.daysLeft === 0 ? 'Today' : days(nextDeadline.daysLeft)) : undefined}>
              {nextDeadline ? <>{nextDeadline.title}<br /><span className="text-ink-dim">due {fmtDate(nextDeadline.due)}</span></>
                : deadlines.data ? 'Nothing due in the next 2 weeks.' : waiting}
            </Note>
          </Arrive>
          <Arrive order={4}>
            <Note label="Next exam" color="var(--color-note-red)" tilt={1}
              big={nextExam ? (nextExam.daysLeft === 0 ? 'Today' : days(nextExam.daysLeft)) : undefined}>
              {nextExam ? <>{nextExam.name}<br /><span className="text-ink-dim">{fmtDate(nextExam.date)}{nextExam.start ? `, ${hhmm(nextExam.start)}` : ''}{nextExam.room ? `, ${nextExam.room}` : ''}</span></>
                : exams.data ? 'No exams added yet.' : waiting}
            </Note>
          </Arrive>
        </div>
      </div>
      <Honesty asOf={s.asOf} />
    </div>
  )
}

const days = (n: number) => `${n} day${n === 1 ? '' : 's'}`

/** Every subject as a ring, most urgent first. Answers "am I safe, and where can I skip?" in one look. */
function SafetyBoard({ s }: { s: AttendanceSummary }) {
  return (
    <section className="board-frame p-4 md:p-6" aria-label="Attendance by subject">
      <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-1">
        <h2 className="font-hand text-2xl font-bold">Where you stand</h2>
        <p className="text-chalk-dim">Overall <span className="font-semibold text-chalk">{fmtPct(s.overall.percent)}</span> · {s.overall.attended} of {s.overall.total} classes</p>
      </div>
      <ul className="mt-4 grid gap-x-3 gap-y-3 sm:grid-cols-3 sm:gap-y-6 xl:grid-cols-5">
        {[...s.subjects].sort(byRisk).map((x) => (
          <li key={x.subjectCode}>
            <Link to="/app/attendance" className="flex h-full items-center gap-4 rounded-sm p-1 transition hover:bg-chalk/5 sm:flex-col sm:gap-2 sm:text-center">
              <Ring percent={x.percent} marks={[s.thresholdPercent, s.clearPercent]} className={`size-20 sm:size-26 ${subjectTone(x)}`}>
                <span className="font-ui text-base font-bold sm:text-lg">{x.percent === null ? '-' : fmtPct(x.percent)}</span>
              </Ring>
              <span className="min-w-0">
                <span className="block leading-tight font-semibold">{x.subjectName}</span>
                <span className={`mt-1 block font-hand text-lg leading-tight ${subjectTone(x)}`}>{shortAdvice(x)}</span>
              </span>
            </Link>
          </li>
        ))}
      </ul>
      <p className="mt-4 text-sm text-chalk-dim">
        The small mark on each ring is your {s.thresholdPercent}% rule{s.clearPercent ? `; the second one is the ${s.clearPercent}% clear line` : ''}.
      </p>
    </section>
  )
}

const WEEK = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const nice = (day: string) => day[0] + day.slice(1).toLowerCase()

/** The next weekday after `date` that has classes in the weekly timetable. */
function nextClassDay(week: Week, date: string): { day: string; classes: ClassItem[] } | null {
  const from = (new Date(date + 'T00:00:00').getDay() + 6) % 7
  for (let i = 1; i <= 7; i++) {
    const day = WEEK[(from + i) % 7]
    const classes = week.days[day]
    if (classes?.length) return { day, classes }
  }
  return null
}

/** The day's classes on ruled paper: finished ones ticked, the current one marked. */
function DayPaper({ today, week, subjects, waiting }: { today?: Today; week?: Week; subjects: SubjectAttendance[]; waiting: string }) {
  const next = today && week ? nextClassDay(week, today.date) : null
  return (
    <section className="paper py-5 pr-4 pl-14" aria-label="Classes">
      <h2 className="font-hand text-2xl font-bold">{today ? fmtDate(today.date) : 'Today'}</h2>
      {!today && <p className="mt-2 text-ink-dim">{waiting}</p>}
      {today && today.classes.length === 0 && <p className="mt-1 font-hand text-lg">No classes today.</p>}
      {today && today.classes.length > 0 && <ClassList classes={today.classes} subjects={subjects} live />}
      {today && today.classes.length > 0 && today.classes.every((c) => c.nowOrNext === 'DONE') && <p className="mt-2 font-hand text-lg">That's it for today.</p>}
      {next && (
        <>
          <h3 className="mt-5 font-hand text-xl font-bold">Next on your timetable: {nice(next.day)}</h3>
          <ClassList classes={next.classes} subjects={subjects} />
        </>
      )}
    </section>
  )
}

function ClassList({ classes, subjects, live = false }: { classes: ClassItem[]; subjects: SubjectAttendance[]; live?: boolean }) {
  return (
    <ol className="mt-2 grid">
      {classes.map((c) => {
        const s = subjects.find((x) => x.subjectCode === c.subjectCode)
        const done = live && c.nowOrNext === 'DONE'
        const now = live && c.nowOrNext === 'NOW'
        return (
          <li key={c.start + c.subjectCode} aria-current={now ? 'time' : undefined}
            className={`relative flex items-start gap-4 rounded-sm py-2 ${now ? 'bg-note/60 px-3' : ''} ${done ? 'text-ink-dim' : ''}`}>
            {done && <span className="absolute top-2.5 -left-10 text-ink-green"><Icon name="check" /></span>}
            {now && <span className="absolute top-2.5 -left-[3.1rem] font-hand font-bold text-ink-red">now</span>}
            <span className="w-12 shrink-0 pt-0.5 font-semibold tabular-nums">{hhmm(c.start)}</span>
            <span className="min-w-0 flex-1">
              <span className="block text-lg leading-snug font-semibold">{c.subjectName}{live && c.nowOrNext === 'NEXT' && <span className="ml-2 font-hand font-normal text-ink-amber">next up</span>}</span>
              <span className="text-sm text-ink-dim">till {hhmm(c.end)}{c.room ? ` · ${c.room}` : ''}{c.kind === 'LECTURE' ? '' : ` · ${c.kind.toLowerCase()}`}</span>
              {s && !done && <span className="block font-hand leading-tight sm:absolute sm:top-2.5 sm:right-3">{shortAdvice(s)}</span>}
            </span>
                      </li>
        )
      })}
    </ol>
  )
}

/** A sticky note that opens the Work page. */
function Note({ label, big, color, tilt, children }: { label: string; big?: string; color: string; tilt: number; children: ReactNode }) {
  return (
    <Link to="/app/work" className="note p-5 pt-6" style={{ '--note': color, transform: `rotate(${tilt}deg)` } as CSSProperties}>
      <span className="font-hand">{label}</span>
      {big && <span className="block font-hand text-4xl leading-tight font-bold">{big}</span>}
      <span className="mt-1 block leading-snug">{children}</span>
    </Link>
  )
}

const said: Record<CheckinStatus, string> = { WENT: 'went', BUNKED: 'bunked', CANCELLED: 'cancelled' }

/** One unmarked class at a time. The next one slides in; a wrong tap can be undone from the message at the bottom. */
function Checkin({ items, subjects }: { items: PendingCheckin[]; subjects: SubjectAttendance[] }) {
  const qc = useQueryClient()
  const toast = useToast()
  const first = items[0]
  const undo = useMutation({
    mutationFn: async (c: PendingCheckin) => {
      const mark = (await getRecentCheckins()).find((r) => r.date === c.date && r.subjectCode === c.subjectCode && hhmm(r.start) === hhmm(c.start))
      if (!mark) throw new Error('Could not find that check-in. Look under recent check-ins on Attendance.')
      return undoCheckin(mark.id)
    },
    onSuccess: () => { void qc.invalidateQueries(); toast('Undone. The class is back on your list.') },
    onError: (e) => toast(e.message),
  })
  const mark = useMutation({
    mutationFn: ({ c, status }: { c: PendingCheckin; status: CheckinStatus }) => checkin([{ date: c.date, start: c.start, subjectCode: c.subjectCode, status }]),
    onSuccess: (_r, { c, status }) => {
      toast(`${c.subjectName}: ${said[status]}.`, () => undo.mutate(c))
      return qc.invalidateQueries() // the buttons stay off until the next class is on screen, so a fast second tap can't mark it by accident
    },
  })
  const busy = mark.isPending || undo.isPending
  const s = subjects.find((x) => x.subjectCode === first.subjectCode)
  return (
    <section className="chalk-panel overflow-hidden border-chalk-yellow/70 p-5 md:p-6" aria-label="Check-in">
      <Label>Did you go? {items.length === 1 ? 'Last one to mark' : `${items.length} classes to mark`}</Label>
      <AnimatePresence mode="popLayout" initial={false}>
        <m.div key={first.date + first.start + first.subjectCode} initial={{ opacity: 0, x: 40 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -40 }} transition={{ duration: 0.22 }}>
          <div className="mt-1 font-hand text-3xl font-bold">{first.subjectName}</div>
          <p className="text-chalk-dim">{fmtDate(first.date)}, {hhmm(first.start)} to {hhmm(first.end)}{s && s.percent !== null ? ` · now at ${fmtPct(s.percent)}` : ''}</p>
        </m.div>
      </AnimatePresence>
      <div className="mt-4 grid grid-cols-3 gap-2 sm:flex">
        <Btn variant="main" className="sm:min-w-28" disabled={busy} onClick={() => mark.mutate({ c: first, status: 'WENT' })}>Went</Btn>
        <Btn className="sm:min-w-28" disabled={busy} onClick={() => mark.mutate({ c: first, status: 'BUNKED' })}>Bunked</Btn>
        <Btn className="px-2 sm:min-w-28" disabled={busy} onClick={() => mark.mutate({ c: first, status: 'CANCELLED' })}>Cancelled</Btn>
      </div>
      {mark.error && <p className="mt-2 text-sm text-chalk-red" role="alert">{mark.error.message}</p>}
    </section>
  )
}
