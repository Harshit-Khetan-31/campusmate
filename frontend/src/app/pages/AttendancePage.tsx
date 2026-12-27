import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { getRecentCheckins, getSummary, setComponent, undoCheckin, whatIf } from '../../api/endpoints'
import type { AttendanceSummary, SubjectAttendance } from '../../api/types'
import { Btn, EmptyData, ErrorBox, Honesty, Label, Skeleton, Panel, StatusTag, Title, ZoneTag, fmtDate, fmtPct, hhmm, statusText, zoneRisk, zoneText } from '../../components/ui'

const risk = (s: SubjectAttendance) => (s.zone ? zoneRisk(s.zone) : s.status === 'DANGER' ? 0 : s.status === 'WARNING' ? 1 : s.status === 'SAFE' ? 2 : 3)
const tone = (s: SubjectAttendance) => (s.zone ? zoneText(s.zone) : statusText(s.status))

export default function AttendancePage() {
  const q = useQuery({ queryKey: ['summary'], queryFn: getSummary })
  const [open, setOpen] = useState<string | null>(null)
  if (q.isLoading) return <Skeleton what="your attendance" />
  if (q.error && !q.data) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  const s = q.data!
  if (s.subjects.length === 0) return <EmptyData what="attendance" />
  const sorted = [...s.subjects].sort((a, b) => risk(a) - risk(b) || (a.percent ?? 0) - (b.percent ?? 0))

  return (
    <div className="grid gap-6">
      <Title sub={s.clearPercent !== null
        ? `${s.clearPercent}% or more is clear. From ${s.thresholdPercent}% up to ${s.clearPercent}% you can apply for the HOD's condonation. Below ${s.thresholdPercent}% is not eligible. Tap a subject to play "what if".`
        : `Your rule: ${s.thresholdPercent}% per subject. Tap a subject to play "what if".`}>Attendance</Title>
      <Panel className="flex flex-wrap items-end gap-x-8 gap-y-2">
        <div>
          <Label>Overall</Label>
          <div className={`chalk-rough font-chalk text-6xl font-bold ${statusText(s.overall.status)}`}>{fmtPct(s.overall.percent)}</div>
        </div>
        <p className="pb-2 font-hand text-lg text-chalk-dim">{s.overall.attended} of {s.overall.total} classes · {s.pendingCount > 0 ? `${s.pendingCount} to mark on Today` : 'all marked'}</p>
      </Panel>
      {s.integrated.length > 0 && <IntegratedCourses courses={s.integrated} />}
      <div className="grid gap-4 md:grid-cols-2">
        {sorted.map((x) => (
          <div key={x.subjectCode} className="chalk-panel">
            <button className="w-full p-5 text-left" aria-expanded={open === x.subjectCode} onClick={() => setOpen(open === x.subjectCode ? null : x.subjectCode)}>
              <div className="flex items-start justify-between gap-3">
                <div>
                  <div className="font-chalk text-2xl font-bold">{x.subjectName}</div>
                  <div className="text-sm text-chalk-dim">{x.subjectCode} · {x.attended} of {x.total}{x.part ? ` · ${x.part === 'LAB' ? 'Lab' : 'Theory'} part` : ''}</div>
                </div>
                {x.zone ? <ZoneTag zone={x.zone} /> : <StatusTag status={x.status} />}
              </div>
              <div className="mt-3 flex items-baseline justify-between gap-3">
                <span className={`font-chalk text-5xl font-bold ${tone(x)}`}>{fmtPct(x.percent)}</span>
                <span className="font-hand text-xl">{headline(x, s)}</span>
              </div>
              {x.zone && <p className="mt-2 text-sm text-chalk-dim">{zoneNote(x, s)}</p>}
            </button>
            {open === x.subjectCode && <WhatIf s={x} />}
            {open === x.subjectCode && <PartOf s={x} all={s.subjects} />}
          </div>
        ))}
      </div>
      <RecentMarks />
      <Honesty asOf={s.asOf} />
    </div>
  )
}

/** The big line on a card: what to do next, against the clear band when the college has one, else against the rule. */
function headline(x: SubjectAttendance, s: AttendanceSummary): string {
  if (x.status === 'NO_CLASSES') return 'no classes yet'
  if (x.zone === 'CLEAR') return x.canSkipClear ? `can bunk ${x.canSkipClear} and stay clear` : 'no bunks before the clear line'
  if (x.zone === 'CONDONATION') return x.clearReachable ? `attend next ${x.mustAttendClear} to be clear` : "can't be clear this sem"
  if (x.zone === 'NOT_ELIGIBLE') return x.reachable ? `attend next ${x.mustAttend} to reach ${s.thresholdPercent}%` : "can't reach the rule this sem"
  return !x.reachable ? "can't reach the rule this sem" : x.status === 'DANGER' ? `attend next ${x.mustAttend}` : x.canSkip > 0 ? `can bunk ${x.canSkip}` : 'no bunks left'
}

/** The second line when the college has bands: what the middle band means for this subject. */
function zoneNote(x: SubjectAttendance, s: AttendanceSummary): string {
  const rule = s.thresholdPercent
  const clear = s.clearPercent
  if (x.zone === 'CLEAR') return x.canSkip > (x.canSkipClear ?? 0) ? `${x.canSkip} bunk${x.canSkip === 1 ? '' : 's'} keep${x.canSkip === 1 ? 's' : ''} you at ${rule}% or more, but below ${clear}% you would have to apply for condonation.` : `The requirement is met, no condonation needed.`
  if (x.zone === 'CONDONATION') return `Below ${clear}%: you can apply for condonation (through your proctor), and the HOD decides. ${x.canSkip === 0 ? 'No bunks left' : `${x.canSkip} more bunk${x.canSkip === 1 ? '' : 's'}`} before you drop below ${rule}%.`
  if (x.zone === 'NOT_ELIGIBLE') return `Below ${rule}% is not acceptable: not eligible in this course.${x.reachable && x.clearReachable ? ` ${x.mustAttendClear} in a row would make it clear.` : ''}`
  return ''
}

/** Integrated courses (theory + lab): each part must meet the rule on its own, so the weakest part decides. */
function IntegratedCourses({ courses }: { courses: AttendanceSummary['integrated'] }) {
  return (
    <Panel>
      <Label>Integrated courses (theory and lab are counted separately)</Label>
      <div className="mt-3 grid gap-4 md:grid-cols-2">
        {courses.map((c) => (
          <div key={c.courseCode} className="chalk-panel p-4">
            <div className="flex items-start justify-between gap-3">
              <div className="font-chalk text-xl font-bold">{c.courseName}</div>
              {c.zone ? <ZoneTag zone={c.zone} /> : <StatusTag status={c.status} />}
            </div>
            <ul className="mt-2 grid gap-1 text-sm">
              {c.parts.map((p) => (
                <li key={p.subjectCode} className="flex flex-wrap justify-between gap-2">
                  <span>{p.part === 'LAB' ? 'Lab' : 'Theory'} <span className="text-chalk-dim">({p.subjectName})</span></span>
                  <span className={`font-semibold ${p.zone ? zoneText(p.zone) : statusText(p.status)}`}>{fmtPct(p.percent)}{p.subjectCode === c.weakestPart ? ' · weakest' : ''}</span>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>
    </Panel>
  )
}

/** Link a subject as the theory or lab part of another, so the app shows the course as one. */
function PartOf({ s, all }: { s: SubjectAttendance; all: SubjectAttendance[] }) {
  const qc = useQueryClient()
  const isPart = s.courseCode !== null && s.courseCode !== s.subjectCode
  const hasParts = s.courseCode === s.subjectCode
  const [parent, setParent] = useState('')
  const [part, setPart] = useState<'LAB' | 'THEORY'>('LAB')
  const save = useMutation({
    mutationFn: (v: { componentOf: string | null; part: 'LAB' | 'THEORY' | null }) => setComponent(s.subjectCode, v.componentOf, v.part),
    onSuccess: (r) => { qc.setQueryData(['summary'], r); qc.invalidateQueries({ queryKey: ['whatif'] }) },
  })
  const options = all.filter((o) => o.subjectCode !== s.subjectCode && (o.courseCode === null || o.courseCode === o.subjectCode))
  return (
    <div className="border-t chalk-line p-5">
      <Label>Part of an integrated course?</Label>
      {hasParts ? (
        <p className="mt-2 font-hand text-lg text-chalk-dim">This is the main subject of an integrated course. Open its lab to change the link.</p>
      ) : isPart ? (
        <div className="mt-2 flex flex-wrap items-center gap-3">
          <span className="font-hand text-lg">The {s.part === 'LAB' ? 'lab' : 'theory'} part of {all.find((o) => o.subjectCode === s.courseCode)?.subjectName ?? s.courseCode}.</span>
          <Btn variant="quiet" onClick={() => save.mutate({ componentOf: null, part: null })} disabled={save.isPending}>Unlink</Btn>
        </div>
      ) : options.length === 0 ? (
        <p className="mt-2 font-hand text-lg text-chalk-dim">Add the lab as its own subject first, then link it here.</p>
      ) : (
        <div className="mt-2 flex flex-wrap items-end gap-3">
          <label className="font-hand">This is the<br />
            <select className="min-h-11 rounded-sm border-2 border-chalk/40 bg-board-dark px-3 text-chalk focus:border-chalk-yellow focus:outline-none" value={part} onChange={(e) => setPart(e.target.value as 'LAB' | 'THEORY')}>
              <option value="LAB">lab</option><option value="THEORY">theory</option>
            </select>
          </label>
          <label className="font-hand">part of<br />
            <select className="min-h-11 rounded-sm border-2 border-chalk/40 bg-board-dark px-3 text-chalk focus:border-chalk-yellow focus:outline-none" value={parent} onChange={(e) => setParent(e.target.value)}>
              <option value="">choose a subject</option>
              {options.map((o) => <option key={o.subjectCode} value={o.subjectCode}>{o.subjectName}</option>)}
            </select>
          </label>
          <Btn onClick={() => save.mutate({ componentOf: parent, part })} disabled={!parent || save.isPending}>Link</Btn>
        </div>
      )}
      {save.error && <p className="mt-2 text-chalk-red" role="alert">{save.error.message}</p>}
    </div>
  )
}

function WhatIf({ s }: { s: SubjectAttendance }) {
  const [attend, setAttend] = useState(0)
  const [miss, setMiss] = useState(1)
  const q = useQuery({ queryKey: ['whatif', s.subjectCode, attend, miss], queryFn: () => whatIf(s.subjectCode, attend, miss) })
  const a = q.data?.after
  const step = (v: number, set: (n: number) => void, label: string) => (
    <div className="flex items-center gap-2">
      <span className="w-20 font-hand">{label}</span>
      <button aria-label={`fewer ${label}`} className="min-h-11 min-w-11 rounded-sm border border-chalk/40" onClick={() => set(Math.max(0, v - 1))}>-</button>
      <span className="w-8 text-center font-chalk text-2xl" aria-live="polite">{v}</span>
      <button aria-label={`more ${label}`} className="min-h-11 min-w-11 rounded-sm border border-chalk/40" onClick={() => set(Math.min(60, v + 1))}>+</button>
    </div>
  )
  return (
    <div className="border-t chalk-line p-5">
      <Label>What if, next few classes</Label>
      <div className="mt-3 flex flex-wrap gap-4">{step(attend, setAttend, 'attend')}{step(miss, setMiss, 'miss')}</div>
      {a && (
        <p className="mt-4 font-hand text-xl">
          You'd be at <span className={tone(a)}>{fmtPct(a.percent)}</span> ({a.attended} of {a.total}),{' '}
          {a.zone === 'CLEAR' ? (a.canSkipClear ? `still clear with ${a.canSkipClear} bunk${a.canSkipClear === 1 ? '' : 's'} left.` : 'clear, but right on the line.')
            : a.zone === 'CONDONATION' ? (a.clearReachable ? `in the condonation band, ${a.mustAttendClear} in a row to be clear.` : 'in the condonation band for good this sem.')
            : a.zone === 'NOT_ELIGIBLE' ? (a.reachable ? `not eligible, ${a.mustAttend} in a row to recover.` : 'not eligible for good this sem.')
            : a.status === 'DANGER' ? (a.reachable ? `below the rule, ${a.mustAttend} in a row to recover.` : 'below the rule for good this sem.') : a.canSkip > 0 ? `still safe with ${a.canSkip} bunk${a.canSkip === 1 ? '' : 's'} left.` : 'right on the edge.'}
        </p>
      )}
      {q.error && <p className="mt-2 text-chalk-red">{q.error.message}</p>}
    </div>
  )
}

function RecentMarks() {
  const qc = useQueryClient()
  const q = useQuery({ queryKey: ['recent'], queryFn: getRecentCheckins })
  const undo = useMutation({ mutationFn: undoCheckin, onSuccess: () => qc.invalidateQueries() })
  if (!q.data || q.data.length === 0) return null
  return (
    <details className="chalk-panel p-5">
      <summary className="cursor-pointer font-hand text-lg">Your recent check-ins ({q.data.length})</summary>
      <ul className="mt-3 grid gap-2">
        {q.data.map((r) => (
          <li key={r.id} className="flex items-center justify-between gap-3">
            <span>{fmtDate(r.date)} {hhmm(r.start)} · {r.subjectCode} · <span className="font-hand">{r.status.toLowerCase()}</span></span>
            <Btn variant="quiet" onClick={() => undo.mutate(r.id)} disabled={undo.isPending}>Undo</Btn>
          </li>
        ))}
      </ul>
    </details>
  )
}
