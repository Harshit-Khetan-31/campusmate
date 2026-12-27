import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { getRecentCheckins, getSummary, setComponent, undoCheckin, whatIf } from '../../api/endpoints'
import type { AttendanceSummary, SubjectAttendance } from '../../api/types'
import { inkTone, longAdvice } from '../../components/attendance'
import { Arrive } from '../../components/motion'
import { Register } from '../../components/Register'
import { Btn, EmptyData, ErrorBox, Honesty, Label, Skeleton, Panel, StatusTag, Title, ZoneTag, fmtDate, fmtPct, hhmm, statusText, zoneText } from '../../components/ui'

export default function AttendancePage() {
  const q = useQuery({ queryKey: ['summary'], queryFn: getSummary })
  if (q.isLoading) return <Skeleton what="your attendance" />
  if (q.error && !q.data) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  const s = q.data!
  if (s.subjects.length === 0) return <EmptyData what="attendance" />

  return (
    <div className="grid gap-7">
      <div className="flex flex-wrap items-end justify-between gap-x-8 gap-y-3">
        <Title sub={s.clearPercent !== null
          ? `${s.clearPercent}% or more is clear. From ${s.thresholdPercent}% up to ${s.clearPercent}% you can apply for the HOD's condonation. Below ${s.thresholdPercent}% is not eligible.`
          : `Your rule is ${s.thresholdPercent}% in every subject.`}>Attendance</Title>
        <p className="mb-6 md:text-right"><b className={`block text-4xl leading-none ${statusText(s.overall.status)}`}>{fmtPct(s.overall.percent)}</b>
          <span className="text-chalk-dim">overall, {s.overall.attended} of {s.overall.total} classes</span>
          {s.pendingCount > 0 && <Link to="/app" className="block text-chalk-yellow underline underline-offset-4">{s.pendingCount} still to mark</Link>}</p>
      </div>
      <Arrive><Register s={s} more={(x) => <><p className="px-4 pt-4 lg:px-6">{longAdvice(x, s)}</p><WhatIf s={x} /><PartOf s={x} all={s.subjects} /></>} /></Arrive>
      {s.integrated.length > 0 && <IntegratedCourses courses={s.integrated} />}
      <RecentMarks />
      <Honesty asOf={s.asOf} />
    </div>
  )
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
              <div className="text-lg font-semibold">{c.courseName}</div>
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
    <div className="border-t border-ink/15 px-4 py-4 lg:px-6">
      <h3 className="font-semibold">Part of an integrated course?</h3>
      {hasParts ? (
        <p className="mt-2  text-ink-dim">This is the main subject of an integrated course. Open its lab to change the link.</p>
      ) : isPart ? (
        <div className="mt-2 flex flex-wrap items-center gap-3">
          <span className="">The {s.part === 'LAB' ? 'lab' : 'theory'} part of {all.find((o) => o.subjectCode === s.courseCode)?.subjectName ?? s.courseCode}.</span>
          <Btn variant="ink" onClick={() => save.mutate({ componentOf: null, part: null })} disabled={save.isPending}>Unlink</Btn>
        </div>
      ) : options.length === 0 ? (
        <p className="mt-2  text-ink-dim">Add the lab as its own subject first, then link it here.</p>
      ) : (
        <div className="mt-2 flex flex-wrap items-end gap-3">
          <label className="font-hand">This is the<br />
            <select className="min-h-11 rounded-sm border-2 border-ink/40 bg-paper px-3 text-ink" value={part} onChange={(e) => setPart(e.target.value as 'LAB' | 'THEORY')}>
              <option value="LAB">lab</option><option value="THEORY">theory</option>
            </select>
          </label>
          <label className="font-hand">part of<br />
            <select className="min-h-11 rounded-sm border-2 border-ink/40 bg-paper px-3 text-ink" value={parent} onChange={(e) => setParent(e.target.value)}>
              <option value="">choose a subject</option>
              {options.map((o) => <option key={o.subjectCode} value={o.subjectCode}>{o.subjectName}</option>)}
            </select>
          </label>
          <Btn variant="ink-main" onClick={() => save.mutate({ componentOf: parent, part })} disabled={!parent || save.isPending}>Link</Btn>
        </div>
      )}
      {save.error && <p className="mt-2 text-ink-red" role="alert">{save.error.message}</p>}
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
      <button aria-label={`fewer ${label}`} className="min-h-11 min-w-11 rounded-sm border-2 border-ink/40 font-bold" onClick={() => set(Math.max(0, v - 1))}>-</button>
      <span className="w-8 text-center text-xl font-bold" aria-live="polite">{v}</span>
      <button aria-label={`more ${label}`} className="min-h-11 min-w-11 rounded-sm border-2 border-ink/40 font-bold" onClick={() => set(Math.min(60, v + 1))}>+</button>
    </div>
  )
  return (
    <div className="border-t border-ink/15 px-4 py-4 lg:px-6">
      <h3 className="font-semibold">What if, over the next few classes</h3>
      <div className="mt-3 flex flex-wrap gap-4">{step(attend, setAttend, 'attend')}{step(miss, setMiss, 'miss')}</div>
      {a && (
        <p className="mt-4 text-lg">
          You'd be at <span className={`font-bold ${inkTone(a)}`}>{fmtPct(a.percent)}</span> ({a.attended} of {a.total}),{' '}
          {a.zone === 'CLEAR' ? (a.canSkipClear ? `still clear with ${a.canSkipClear} bunk${a.canSkipClear === 1 ? '' : 's'} left.` : 'clear, but right on the line.')
            : a.zone === 'CONDONATION' ? (a.clearReachable ? `in the condonation band, ${a.mustAttendClear} in a row to be clear.` : 'in the condonation band for good this sem.')
            : a.zone === 'NOT_ELIGIBLE' ? (a.reachable ? `not eligible, ${a.mustAttend} in a row to recover.` : 'not eligible for good this sem.')
            : a.status === 'DANGER' ? (a.reachable ? `below the rule, ${a.mustAttend} in a row to recover.` : 'below the rule for good this sem.') : a.canSkip > 0 ? `still safe with ${a.canSkip} bunk${a.canSkip === 1 ? '' : 's'} left.` : 'right on the edge.'}
        </p>
      )}
      {q.error && <p className="mt-2 text-ink-red">{q.error.message}</p>}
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
      <summary className="cursor-pointer font-semibold">Your recent check-ins ({q.data.length})</summary>
      <ul className="mt-3 grid gap-2">
        {q.data.map((r) => (
          <li key={r.id} className="flex items-center justify-between gap-3">
            <span>{fmtDate(r.date)} {hhmm(r.start)} · {r.subjectCode} · {r.status.toLowerCase()}</span>
            <Btn variant="quiet" onClick={() => undo.mutate(r.id)} disabled={undo.isPending}>Undo</Btn>
          </li>
        ))}
      </ul>
    </details>
  )
}
