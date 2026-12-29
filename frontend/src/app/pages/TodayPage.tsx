import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { getDeadlines, getExams, getPending, getSummary, getToday, getWeek } from '../../api/endpoints'
import type { AttendanceSummary, CheckinStatus, ClassItem, Mood, PendingCheckin, SubjectAttendance, Week } from '../../api/types'
import { bunksLeft, byRisk, shortAdvice, subjectTone } from '../../components/attendance'
import { Icon } from '../../components/icons'
import type { IconName } from '../../components/icons'
import { Arrive } from '../../components/motion'
import { useCheckin } from '../../components/useCheckin'
import { Btn, ErrorBox, Honesty, MateFace, Skeleton, fmtDate, fmtPct, hhmm } from '../../components/ui'

/** Home answers one thing first: which of today's classes must I go to? Then every subject, then what is due. */
export default function TodayPage() {
  // The heavy read goes first on its own; the light ones follow. On the small free server, many at once slow each other down.
  const summary = useQuery({ queryKey: ['summary'], queryFn: getSummary })
  const rest = summary.isSuccess && summary.isFetched // a saved answer does not count: the server may still be waking
  const pending = useQuery({ queryKey: ['pending'], queryFn: getPending, enabled: rest })
  const today = useQuery({ queryKey: ['today'], queryFn: getToday, enabled: rest })
  const deadlines = useQuery({ queryKey: ['deadlines', 14], queryFn: () => getDeadlines(14), enabled: rest })
  const exams = useQuery({ queryKey: ['exams'], queryFn: getExams, enabled: rest })
  // Only when nothing is left today: then the next day that has classes is shown.
  const dayOver = !!today.data && today.data.classes.every((c) => c.nowOrNext === 'DONE')
  const week = useQuery({ queryKey: ['week'], queryFn: getWeek, enabled: dayOver })

  if (summary.isLoading) return <Skeleton what="today" />
  if (summary.error && !summary.data) return <ErrorBox error={summary.error} retry={() => summary.refetch()} />

  const s = summary.data!
  const find = (c: ClassItem) => s.subjects.find((x) => x.subjectCode === c.subjectCode)
  const classes = today.data?.classes ?? []
  const next = today.data && dayOver && week.data ? nextClassDay(week.data, today.data.date, today.data.lastWorkingDay) : null
  const older = pending.data?.filter((p) => p.date !== today.data?.date || !classes.some((c) => same(c, p))) ?? []
  const nextDeadline = deadlines.data?.find((d) => !d.done)
  const nextExam = exams.data?.[0]
  const waiting = summary.isError ? 'Not available right now' : 'Loading...'
  const lastDay = today.data?.lastWorkingDay
  const over = !!lastDay && (today.data!.date > lastDay || (today.data!.date === lastDay && dayOver)) // no classes left: "attend next 8" would be nonsense
  const say = headline(today.data ? classes : undefined, find, next?.day, today.data?.lastWorkingDay)

  return (
    <div className="grid gap-8">
      <header className="flex items-start gap-4">
        <MateFace mood={say.mood} size={60} />
        <div className="min-w-0">
          <h1 className="font-hand text-4xl leading-tight font-bold text-balance md:text-5xl lg:text-6xl">{say.big}</h1>
          <p className="mt-1 font-hand text-lg text-chalk-dim md:text-xl">{say.small || (today.data ? fmtDate(today.data.date) : waiting)}</p>
        </div>
      </header>

      {older.length > 0 && today.data && <OlderCheckin items={older} />}
      {classes.length > 0 && <Classes label="Today's classes" classes={classes} find={find} pending={pending.data} date={today.data!.date} />}
      {next && (
        <section>
          <h2 className="mb-3 font-hand text-2xl font-bold">Next: {nice(next.day)}</h2>
          <Classes label={`${nice(next.day)}'s classes`} classes={next.classes} find={find} />
        </section>
      )}
      {s.subjects.length > 0 && <Arrive order={4}><Subjects s={s} over={over} /></Arrive>}

      <div className="grid gap-x-8 gap-y-2 border-t border-chalk/20 pt-3 sm:grid-cols-2">
        <Line icon="work" tone="text-chalk-yellow">
          {nextDeadline ? <><b>{nextDeadline.title}</b> <span className="text-chalk-dim">{nextDeadline.daysLeft < 0 ? 'is overdue' : nextDeadline.daysLeft === 0 ? 'is due today' : `due in ${days(nextDeadline.daysLeft)}`}, {fmtDate(nextDeadline.due)}</span></>
            : deadlines.data ? 'Nothing due in the next 2 weeks.' : waiting}
        </Line>
        <Line icon="attendance" tone="text-chalk-red">
          {nextExam ? <><b>{nextExam.name}</b> <span className="text-chalk-dim">{nextExam.daysLeft === 0 ? 'is today' : `in ${days(nextExam.daysLeft)}`}, {fmtDate(nextExam.date)}{nextExam.room ? `, ${nextExam.room}` : ''}</span></>
            : exams.data ? 'No exams added yet.' : waiting}
        </Line>
      </div>
      <Honesty asOf={s.asOf} />
    </div>
  )
}

const days = (n: number) => `${n} day${n === 1 ? '' : 's'}`
const same = (c: ClassItem, p: PendingCheckin) => c.subjectCode === p.subjectCode && hhmm(c.start) === hhmm(p.start)
type Find = (c: ClassItem) => SubjectAttendance | undefined
const mustGo = (x: SubjectAttendance | undefined, c: ClassItem) => !!x && x.status !== 'NO_CLASSES' && bunksLeft(x) < (c.countsAs ?? 1)
const names = (l: string[]) => (l.length > 2 ? `${l.slice(0, 2).join(', ')} aur ${l.length - 2} aur` : l.join(' aur '))

/** Mate's one line for the day. It only repeats what Java said about each subject. */
function headline(classes: ClassItem[] | undefined, find: Find, nextDay?: string, lastDay?: string | null): { big: ReactNode; small: string; mood: Mood } {
  if (!classes) return { big: 'Ek second...', small: '', mood: 'neutral' }
  const then = nextDay ? `Agli class ${nice(nextDay)} ko hai.` : ''
  if (!nextDay && lastDay && classes.every((c) => c.nowOrNext === 'DONE')) return { big: 'Semester ki classes khatam.', small: `Last working day ${fmtDate(lastDay)}. Naya sem shuru ho toh Mate ko nayi date bata dena.`, mood: 'chill' }
  if (classes.length === 0) return { big: 'Aaj koi class nahi.', small: then, mood: 'chill' }
  const left = classes.filter((c) => c.nowOrNext !== 'DONE')
  if (left.length === 0) return { big: 'Aaj ki classes khatam.', small: then, mood: 'chill' }
  const uniq = (f: (x: SubjectAttendance | undefined, c: ClassItem) => boolean) => [...new Set(left.filter((c) => f(find(c), c)).map((c) => c.subjectName))]
  const must = uniq(mustGo), free = uniq((x, c) => !!x && x.status !== 'NO_CLASSES' && !mustGo(x, c))
  if (must.length) return { big: <>Aaj <span className="text-chalk-yellow">{names(must)}</span> mat chhodna.</>, small: free.length ? `${names(free)} mein bunk ki jagah hai.` : '', mood: 'nudge' }
  return free.length ? { big: 'Aaj thoda aaram hai.', small: `${names(free)} mein bunk ki jagah hai. Zaroorat ho tabhi use karna.`, mood: 'chill' } : { big: `Aaj ${left.length} class baaki hai.`, small: '', mood: 'neutral' }
}

/** One ticket per class: the finished one asks if you went, the others are stamped. */
function Classes({ label, classes, find, pending, date }: { label: string; classes: ClassItem[]; find: Find; pending?: PendingCheckin[]; date?: string }) {
  const { mark, busy, error } = useCheckin()
  return (
    <section aria-label={label}>
      <ul className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        {classes.map((c, i) => {
          const x = find(c), done = !!date && c.nowOrNext === 'DONE', now = !!date && c.nowOrNext === 'NOW'
          const ask = done ? pending?.find((p) => p.date === date && same(c, p)) : undefined
          return (
            <li key={c.start + c.subjectCode} aria-current={now ? 'time' : undefined}>
              <Arrive order={i} className="h-full">
                <div className={`ticket ${now ? 'ticket-now' : done ? 'ticket-done' : ''}`}>
                  <p className="flex items-baseline justify-between gap-3"><b className="font-hand text-3xl tabular-nums">{hhmm(c.start)}</b>
                    <span className="text-sm text-ink-dim">{now ? 'happening now' : done ? 'finished' : date && c.nowOrNext === 'NEXT' ? 'next' : ''}</span></p>
                  <h3 className="text-xl leading-snug font-semibold">{c.subjectName}</h3>
                  <p className="text-sm text-ink-dim">till {hhmm(c.end)}{c.room ? `, ${c.room}` : ''}{c.kind === 'LECTURE' ? '' : `, ${c.kind.toLowerCase()}`}</p>
                  <div className="mt-auto pt-4">
                    {ask ? <Marks onMark={(st) => mark(ask, st)} busy={busy} />
                      : done ? <p className="flex items-center gap-2 text-ink-dim">{pending && <><Icon name="check" size={18} />Done</>}</p>
                      : x && x.status !== 'NO_CLASSES' && <p className="flex min-h-11 items-center justify-between gap-3">
                        <span className={`stamp ${mustGo(x, c) ? 'text-ink-red' : 'text-ink-green'}`}>{mustGo(x, c) ? 'Must go' : 'Can bunk'}</span>
                        <span className="text-right text-sm text-ink-dim">{mustGo(x, c) ? shortAdvice(x) : `${bunksLeft(x)} left`}</span></p>}
                  </div>
                </div>
              </Arrive>
            </li>
          )
        })}
      </ul>
      {error && <p className="mt-2 text-chalk-red" role="alert">{error.message}</p>}
    </section>
  )
}

function Marks({ onMark, busy, chalk = false }: { onMark: (s: CheckinStatus) => void; busy: boolean; chalk?: boolean }) {
  return (
    <div role="group" aria-label="Did you go?" className="flex flex-wrap items-center gap-2">
      {!chalk && <span className="w-full font-hand text-lg leading-tight">Did you go?</span>}
      <Btn variant={chalk ? 'main' : 'ink-main'} className="px-3!" disabled={busy} onClick={() => onMark('WENT')}>Went</Btn>
      <Btn variant={chalk ? 'ghost' : 'ink'} className="px-3!" disabled={busy} onClick={() => onMark('BUNKED')}>Bunked</Btn>
      <Btn variant={chalk ? 'ghost' : 'ink'} className="px-3!" disabled={busy} onClick={() => onMark('CANCELLED')}>Cancelled</Btn>
    </div>
  )
}

/** Classes from earlier days that were never marked, one at a time. */
function OlderCheckin({ items }: { items: PendingCheckin[] }) {
  const { mark, busy, error } = useCheckin()
  const c = items[0]
  return (
    <section className="chalk-panel flex flex-wrap items-center justify-between gap-x-6 gap-y-3 px-4 py-3 md:px-5" aria-label="Earlier classes to mark">
      <p><b>{c.subjectName}</b>, {fmtDate(c.date)} at {hhmm(c.start)}. Did you go?{items.length > 1 && <span className="block text-sm text-chalk-dim">{items.length} earlier classes to mark</span>}</p>
      <Marks chalk busy={busy} onMark={(st) => mark(c, st)} />
      {error && <p className="w-full text-sm text-chalk-red" role="alert">{error.message}</p>}
    </section>
  )
}

function Subjects({ s, over }: { s: AttendanceSummary; over: boolean }) {
  return (
    <section aria-label="Your subjects">
      <h2 className="flex justify-between gap-4 border-b border-chalk/20 pb-2 text-chalk-dim"><span>All subjects, {s.thresholdPercent}% rule</span><span>Overall <b className="text-chalk">{fmtPct(s.overall.percent)}</b></span></h2>
      <ul className="grid gap-x-6 lg:grid-cols-[repeat(auto-fit,minmax(9.5rem,1fr))]">
        {[...s.subjects].sort(byRisk).map((x) => (
          <li key={x.subjectCode} className="border-b border-chalk/20 lg:border-0">
            <Link to="/app/attendance" className="flex min-h-12 items-baseline justify-between gap-3 py-2.5 transition hover:text-chalk-yellow lg:block">
              <span className="block leading-tight text-chalk-dim">{x.subjectName}</span>
              <span className="shrink-0 text-right lg:text-left"><b className={`text-xl lg:block lg:text-3xl ${subjectTone(x)}`}>{fmtPct(x.percent)}</b> <span className="font-hand text-lg leading-tight">{over ? `${x.attended} of ${x.total}` : shortAdvice(x)}</span></span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  )
}

function Line({ icon, tone, children }: { icon: IconName; tone: string; children: ReactNode }) {
  return <Link to="/app/work" className="flex min-h-11 items-center gap-3 transition hover:text-chalk-yellow"><Icon name={icon} className={tone} /><span>{children}</span></Link>
}

const WEEK = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const nice = (day: string) => day[0] + day.slice(1).toLowerCase()

/** The next weekday after `date` that has classes in the weekly timetable. */
function nextClassDay(week: Week, date: string, lastDay: string | null): { day: string; classes: ClassItem[] } | null {
  const from = (new Date(date + 'T00:00:00').getDay() + 6) % 7
  for (let i = 1; i <= 7; i++) {
    const d = new Date(date + 'T00:00:00')
    d.setDate(d.getDate() + i)
    if (lastDay && d > new Date(lastDay + 'T00:00:00')) return null
    const day = WEEK[(from + i) % 7]
    const classes = week.days[day]
    if (classes?.length) return { day, classes }
  }
  return null
}
