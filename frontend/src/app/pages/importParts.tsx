import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { autoImport, downloadTemplate, quickAdd } from '../../api/endpoints'
import type { ImportResult } from '../../api/types'
import { Btn, Panel } from '../../components/ui'

type Row = { name: string; attended: string; total: string }

/** Path 1: type subjects and totals by hand. */
export function QuickAdd({ onDone }: { onDone: () => void }) {
  const [rows, setRows] = useState<Row[]>([{ name: '', attended: '', total: '' }, { name: '', attended: '', total: '' }])
  const save = useMutation({
    mutationFn: () => quickAdd(rows.filter((r) => r.name.trim()).map((r) => ({
      name: r.name.trim(), attended: Number(r.attended || 0), total: Number(r.total || 0),
    }))),
    onSuccess: onDone,
  })
  const set = (i: number, k: keyof Row, v: string) => setRows((rs) => rs.map((r, j) => (j === i ? { ...r, [k]: v } : r)))
  const bad = rows.some((r) => r.name.trim() && Number(r.attended) > Number(r.total))
  const cell = 'min-h-11 w-full rounded-sm border-2 border-chalk/30 bg-board-dark/60 px-3 text-base text-chalk focus:border-chalk-yellow focus:outline-none'

  return (
    <Panel>
      <div className="grid grid-cols-[minmax(0,2fr)_minmax(0,1fr)_minmax(0,1fr)] gap-2 font-hand text-sm text-chalk-dim">
        <span>Subject</span><span>Attended</span><span>Held</span>
      </div>
      {rows.map((r, i) => (
        <div key={i} className="mt-2 grid grid-cols-[minmax(0,2fr)_minmax(0,1fr)_minmax(0,1fr)] gap-2">
          <input aria-label={`Subject ${i + 1} name`} className={cell} value={r.name} placeholder="e.g. DBMS" onChange={(e) => set(i, 'name', e.target.value)} />
          <input aria-label={`Subject ${i + 1} attended`} className={cell} inputMode="numeric" value={r.attended} placeholder="31" onChange={(e) => set(i, 'attended', e.target.value.replace(/\D/g, ''))} />
          <input aria-label={`Subject ${i + 1} held`} className={cell} inputMode="numeric" value={r.total} placeholder="40" onChange={(e) => set(i, 'total', e.target.value.replace(/\D/g, ''))} />
        </div>
      ))}
      {bad && <p className="mt-2 text-sm text-chalk-red">Attended can't be more than held.</p>}
      {save.error && <p className="mt-2 text-sm text-chalk-red" role="alert">{save.error.message}</p>}
      <div className="mt-4 flex flex-wrap gap-3">
        <Btn onClick={() => setRows((rs) => [...rs, { name: '', attended: '', total: '' }])} disabled={rows.length >= 20}>Add subject</Btn>
        <Btn variant="main" disabled={bad || save.isPending || !rows.some((r) => r.name.trim() && r.total)} onClick={() => save.mutate()}>
          {save.isPending ? 'Saving...' : 'Save my attendance'}
        </Btn>
      </div>
      <p className="mt-3 text-sm text-chalk-dim">Totals count as of today. Add your timetable later so I can ask about each class.</p>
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
