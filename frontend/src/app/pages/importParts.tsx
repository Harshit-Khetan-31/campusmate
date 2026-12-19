import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { autoImport, downloadTemplate, getSubjects, quickAdd, renameSubject } from '../../api/endpoints'
import type { ImportResult, SubjectInfo, SubjectNote } from '../../api/types'
import { Btn, Label, Panel } from '../../components/ui'

type Row = { code?: string; name: string; attended: string; total: string; note?: string }
const blank = (): Row => ({ name: '', attended: '', total: '' })

/**
 * Path 1: attendance by hand. Subjects the student already has (for example from a timetable photo) that still have no
 * attendance are filled in as rows, so only the numbers are typed. Subjects that are not in the timetable can be added too.
 */
export function QuickAdd({ onDone }: { onDone: () => void }) {
  const subjects = useQuery({ queryKey: ['subjects'], queryFn: getSubjects })
  if (subjects.isLoading) return <Panel><p className="font-hand text-lg text-chalk-dim" role="status">Looking for your subjects...</p></Panel>
  const pending = (subjects.data ?? []).filter((x) => !x.hasAttendance)
  // a new key (after a save or an import) starts the form again from the current subjects
  return <QuickAddForm key={pending.map((x) => x.code).join('|')} pending={pending} onDone={onDone} />
}

function QuickAddForm({ pending, onDone }: { pending: SubjectInfo[]; onDone: () => void }) {
  const qc = useQueryClient()
  const [rows, setRows] = useState<Row[]>(() => [
    ...pending.map((x) => ({ code: x.code, name: x.name, attended: '', total: '', note: x.inTimetable ? 'from your timetable' : undefined })),
    ...(pending.length === 0 ? [blank(), blank()] : [blank()]),
  ])
  const save = useMutation({
    // subjects the student left empty are skipped for now; typed-in new subjects are always sent
    mutationFn: () => quickAdd(rows.filter((r) => r.name.trim() && (r.total !== '' || !r.code)).map((r) => ({
      ...(r.code ? { code: r.code } : {}), name: r.name.trim(), attended: Number(r.attended || 0), total: Number(r.total || 0),
    }))),
    onSuccess: () => { qc.invalidateQueries(); onDone() },
  })
  const set = (i: number, k: keyof Row, v: string) => setRows((rs) => rs.map((r, j) => (j === i ? { ...r, [k]: v } : r)))
  const bad = rows.some((r) => r.name.trim() && Number(r.attended) > Number(r.total))
  const cell = 'min-h-11 w-full rounded-sm border-2 border-chalk/30 bg-board-dark/60 px-3 text-base text-chalk focus:border-chalk-yellow focus:outline-none'

  return (
    <Panel>
      {pending.length > 0 && (
        <p className="mb-3 font-hand text-lg">
          These {pending.length} subjects are already in your account (from your timetable). Type how many classes you attended and how many were held.
          Leave a subject empty to skip it for now.
        </p>
      )}
      <div className="grid grid-cols-[minmax(0,2fr)_minmax(0,1fr)_minmax(0,1fr)] gap-2 font-hand text-sm text-chalk-dim">
        <span>Subject</span><span>Attended</span><span>Held</span>
      </div>
      {rows.map((r, i) => (
        <div key={i} className="mt-2 grid grid-cols-[minmax(0,2fr)_minmax(0,1fr)_minmax(0,1fr)] gap-2">
          <div>
            <input aria-label={`Subject ${i + 1} name`} className={cell} value={r.name} placeholder="e.g. DBMS" onChange={(e) => set(i, 'name', e.target.value)} />
            {r.code && <span className="mt-0.5 block text-xs text-chalk-dim">{r.code}{r.note ? ` · ${r.note}` : ''}</span>}
          </div>
          <input aria-label={`Subject ${i + 1} attended`} className={cell} inputMode="numeric" value={r.attended} placeholder={r.code ? 'attended' : '31'} onChange={(e) => set(i, 'attended', e.target.value.replace(/\D/g, ''))} />
          <input aria-label={`Subject ${i + 1} held`} className={cell} inputMode="numeric" value={r.total} placeholder={r.code ? 'held' : '40'} onChange={(e) => set(i, 'total', e.target.value.replace(/\D/g, ''))} />
        </div>
      ))}
      {bad && <p className="mt-2 text-sm text-chalk-red">Attended can't be more than held.</p>}
      {save.error && <p className="mt-2 text-sm text-chalk-red" role="alert">{save.error.message}</p>}
      <div className="mt-4 flex flex-wrap gap-3">
        <Btn onClick={() => setRows((rs) => [...rs, blank()])} disabled={rows.length >= 20}>Add a subject that is not listed</Btn>
        <Btn variant="main" disabled={bad || save.isPending || !rows.some((r) => r.name.trim() && r.total)} onClick={() => save.mutate()}>
          {save.isPending ? 'Saving...' : 'Save my attendance'}
        </Btn>
      </div>
      <p className="mt-3 text-sm text-chalk-dim">Totals count as of today. {pending.length === 0 ? 'Add your timetable later so I can ask about each class.' : 'Your timetable is already in, so Today can ask about each class.'}</p>
    </Panel>
  )
}

/** After a timetable or attendance file: which subject texts were matched to your subjects and which became new subjects. */
export function SubjectNotes({ notes }: { notes: SubjectNote[] | undefined }) {
  if (!notes || notes.length === 0) return null
  const made = notes.filter((n) => n.isNew)
  const matched = notes.filter((n) => !n.isNew)
  return (
    <div className="mt-2 grid gap-1 text-sm">
      {made.length > 0 && (
        <p><span className="font-hand text-chalk-yellow">New subjects:</span> {made.map((n) => (n.label === n.code ? n.code : `${n.label} (${n.code})`)).join(', ')}.
          <span className="text-chalk-dim"> You can rename them under Your subjects.</span></p>
      )}
      {matched.length > 0 && (
        <p><span className="font-hand text-chalk-green">Matched to subjects you have:</span> {matched.map((n) => `${n.label} → ${n.name} (${n.code})`).join(', ')}.</p>
      )}
    </div>
  )
}

/** Names come from timetable photos ("ETC-I", "CHE"), so they can be changed here. */
export function SubjectsPanel() {
  const qc = useQueryClient()
  const q = useQuery({ queryKey: ['subjects'], queryFn: getSubjects })
  const [edits, setEdits] = useState<Record<string, string>>({})
  const rename = useMutation({
    mutationFn: ({ code, name }: { code: string; name: string }) => renameSubject(code, name),
    onSuccess: (list, v) => { qc.setQueryData(['subjects'], list); qc.invalidateQueries({ queryKey: ['summary'] }); setEdits(({ [v.code]: _gone, ...rest }) => rest) },
  })
  if (!q.data || q.data.length === 0) return null
  const cell = 'min-h-10 w-full rounded-sm border border-chalk/30 bg-board-dark/60 px-2 text-chalk focus:border-chalk-yellow focus:outline-none'
  return (
    <Panel>
      <Label>Your subjects</Label>
      <ul className="mt-3 grid gap-2">
        {q.data.map((x) => {
          const value = edits[x.code] ?? x.name
          const changed = value.trim() !== x.name && value.trim() !== ''
          return (
            <li key={x.code} className="grid grid-cols-[5rem_minmax(0,1fr)_auto] items-center gap-3">
              <span className="font-semibold">{x.code}</span>
              <div>
                <input aria-label={`Name of ${x.code}`} className={cell} value={value} maxLength={120}
                  onChange={(e) => setEdits((m) => ({ ...m, [x.code]: e.target.value }))}
                  onKeyDown={(e) => { if (e.key === 'Enter' && changed) rename.mutate({ code: x.code, name: value }) }} />
                <span className="text-xs text-chalk-dim">{[x.inTimetable ? 'in your timetable' : 'not in a timetable yet', x.hasAttendance ? 'has attendance' : 'no attendance yet'].join(' · ')}</span>
              </div>
              <Btn variant="quiet" disabled={!changed || rename.isPending} onClick={() => rename.mutate({ code: x.code, name: value })}>Save</Btn>
            </li>
          )
        })}
      </ul>
      {rename.error && <p className="mt-2 text-sm text-chalk-red" role="alert">{rename.error.message}</p>}
    </Panel>
  )
}

/** Path 2: drop any number of CSV/XLSX files; the backend detects each one and shows what it found before saving. */
export function DropImport({ onDone }: { onDone: () => void }) {
  const [files, setFiles] = useState<File[]>([])
  const [results, setResults] = useState<ImportResult[] | null>(null)
  const [over, setOver] = useState(false)
  const preview = useMutation({ mutationFn: (fs: File[]) => autoImport(fs, false, true), onSuccess: setResults })
  const commit = useMutation({ mutationFn: () => autoImport(files, true, true), onSuccess: (r) => { setResults(r); if (r.some((x) => x.imported > 0)) onDone() } })

  const take = (list: FileList | null) => {
    if (!list) return
    const fs = Array.from(list).slice(0, 10)
    setFiles(fs)
    setResults(null)
    preview.mutate(fs)
  }
  const anyClean = results?.some((r) => r.errors.length === 0 && r.type)

  return (
    <Panel>
      <label
        onDragOver={(e) => { e.preventDefault(); setOver(true) }}
        onDragLeave={() => setOver(false)}
        onDrop={(e) => { e.preventDefault(); setOver(false); take(e.dataTransfer.files) }}
        className={`grid min-h-40 cursor-pointer place-items-center rounded-sm border-2 border-dashed p-6 text-center font-hand text-xl ${over ? 'border-chalk-yellow text-chalk-yellow' : 'border-chalk/40'}`}>
        <span>Drop CSV or Excel files here, or tap to choose<br /><span className="text-base text-chalk-dim">timetable, attendance, subjects, deadlines, exams, grades, marks, holidays</span></span>
        <input type="file" multiple accept=".csv,.xlsx" className="sr-only" onChange={(e) => take(e.target.files)} />
      </label>
      {preview.isPending && <p className="mt-4 font-hand text-chalk-dim">Reading your files...</p>}
      {preview.error && <p className="mt-4 text-chalk-red" role="alert">{preview.error.message}</p>}
      {results && (
        <ul className="mt-4 grid gap-3">
          {results.map((r) => (
            <li key={r.fileName} className="chalk-panel p-4">
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <span className="font-semibold">{r.fileName}</span>
                <span className={`font-hand ${r.errors.length ? 'text-chalk-red' : 'text-chalk-green'}`}>
                  {r.type ? `${r.type}: ${r.valid} of ${r.rowsRead} rows ok` : 'not recognised'}{r.imported ? `, ${r.imported} saved` : ''}
                </span>
              </div>
              {r.errors.slice(0, 3).map((e, i) => (
                <p key={i} className="mt-1 text-sm text-chalk-red">Row {e.row}{e.field ? ` (${e.field})` : ''}: {e.message}</p>
              ))}
              {r.errors.length > 3 && <p className="mt-1 text-sm text-chalk-dim">and {r.errors.length - 3} more. Fix them and drop the file again.</p>}
              <SubjectNotes notes={r.subjects} />
            </li>
          ))}
        </ul>
      )}
      {results && (
        <div className="mt-4 flex flex-wrap items-center gap-3">
          <Btn variant="main" disabled={!anyClean || commit.isPending} onClick={() => commit.mutate()}>
            {commit.isPending ? 'Importing...' : 'Looks good, import'}
          </Btn>
          <span className="text-sm text-chalk-dim">Files with problems are skipped. Nothing is half-saved.</span>
        </div>
      )}
      {commit.error && <p className="mt-2 text-chalk-red" role="alert">{commit.error.message}</p>}
    </Panel>
  )
}

const TEMPLATES = ['subjects', 'timetable', 'attendance-summary', 'attendance-daily', 'deadlines', 'exams', 'grades', 'marks', 'holidays']

export function TemplateLinks() {
  return (
    <p className="text-sm text-chalk-dim">
      Templates:{' '}
      {TEMPLATES.map((t, i) => (
        <span key={t}>
          <button className="text-chalk underline underline-offset-2 hover:text-chalk-yellow" onClick={() => downloadTemplate(t)}>{t}</button>
          {i < TEMPLATES.length - 1 ? ', ' : ''}
        </span>
      ))}
    </p>
  )
}
