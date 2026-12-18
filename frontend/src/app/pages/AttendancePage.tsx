import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { getRecentCheckins, getSummary, undoCheckin, whatIf } from '../../api/endpoints'
import type { SubjectAttendance } from '../../api/types'
import { Btn, EmptyData, ErrorBox, Honesty, Label, Loading, Panel, StatusTag, Title, fmtDate, fmtPct, hhmm, statusText } from '../../components/ui'

const risk = (s: SubjectAttendance) => (s.status === 'DANGER' ? 0 : s.status === 'WARNING' ? 1 : s.status === 'SAFE' ? 2 : 3)

export default function AttendancePage() {
  const q = useQuery({ queryKey: ['summary'], queryFn: getSummary })
  const [open, setOpen] = useState<string | null>(null)
  if (q.isLoading) return <Loading what="your attendance" />
  if (q.error) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  const s = q.data!
  if (s.subjects.length === 0) return <EmptyData what="attendance" />
  const sorted = [...s.subjects].sort((a, b) => risk(a) - risk(b) || (a.percent ?? 0) - (b.percent ?? 0))

  return (
    <div className="grid gap-6">
      <Title sub={`Your rule: ${s.thresholdPercent}% per subject. Tap a subject to play "what if".`}>Attendance</Title>
      <Panel className="flex flex-wrap items-end gap-x-8 gap-y-2">
        <div>
          <Label>Overall</Label>
          <div className={`chalk-rough font-chalk text-6xl font-bold ${statusText(s.overall.status)}`}>{fmtPct(s.overall.percent)}</div>
        </div>
        <p className="pb-2 font-hand text-lg text-chalk-dim">{s.overall.attended} of {s.overall.total} classes · {s.pendingCount > 0 ? `${s.pendingCount} to mark on Today` : 'all marked'}</p>
      </Panel>
      <div className="grid gap-4 md:grid-cols-2">
        {sorted.map((x) => (
          <div key={x.subjectCode} className="chalk-panel">
            <button className="w-full p-5 text-left" aria-expanded={open === x.subjectCode} onClick={() => setOpen(open === x.subjectCode ? null : x.subjectCode)}>
              <div className="flex items-start justify-between gap-3">
                <div>
                  <div className="font-chalk text-2xl font-bold">{x.subjectName}</div>
                  <div className="text-sm text-chalk-dim">{x.subjectCode} · {x.attended} of {x.total}</div>
                </div>
                <StatusTag status={x.status} />
              </div>
              <div className="mt-3 flex items-baseline justify-between gap-3">
                <span className={`font-chalk text-5xl font-bold ${statusText(x.status)}`}>{fmtPct(x.percent)}</span>
                <span className="font-hand text-xl">
                  {x.status === 'NO_CLASSES' ? 'no classes yet' : !x.reachable ? "can't reach the rule this sem" : x.status === 'DANGER' ? `attend next ${x.mustAttend}` : x.canSkip > 0 ? `can bunk ${x.canSkip}` : 'no bunks left'}
                </span>
              </div>
            </button>
            {open === x.subjectCode && <WhatIf s={x} />}
          </div>
        ))}
      </div>
      <RecentMarks />
      <Honesty asOf={s.asOf} />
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
          You'd be at <span className={statusText(a.status)}>{fmtPct(a.percent)}</span> ({a.attended} of {a.total}),{' '}
          {a.status === 'DANGER' ? (a.reachable ? `below the rule, ${a.mustAttend} in a row to recover.` : 'below the rule for good this sem.') : a.canSkip > 0 ? `still safe with ${a.canSkip} bunk${a.canSkip === 1 ? '' : 's'} left.` : 'right on the edge.'}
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
