import { useMutation } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { autoImport, readPhoto } from '../../api/endpoints'
import type { ImportResult, PhotoRead } from '../../api/types'
import { Btn, Panel } from '../../components/ui'
import { SubjectNotes } from './importParts'

const TYPES: [string, string][] = [
  ['auto', 'Let Mate work it out'],
  ['timetable', 'Timetable'],
  ['attendance-summary', 'Attendance report'],
  ['subjects', 'Subject list'],
  ['deadlines', 'Assignments / deadlines'],
  ['exams', 'Exam schedule'],
  ['holidays', 'Holiday list'],
  ['grades', 'Grade card'],
  ['marks', 'Internal marks (CIE) sheet'],
]
const LABEL: Record<string, string> = Object.fromEntries(TYPES)

/** Phone photos are large: shrink to at most 2000 px on the long side as JPEG before upload. */
async function shrink(file: File): Promise<Blob> {
  try {
    const bmp = await createImageBitmap(file)
    const scale = Math.min(1, 2000 / Math.max(bmp.width, bmp.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(bmp.width * scale)
    canvas.height = Math.round(bmp.height * scale)
    canvas.getContext('2d')!.drawImage(bmp, 0, 0, canvas.width, canvas.height)
    bmp.close()
    const blob = await new Promise<Blob | null>((r) => canvas.toBlob(r, 'image/jpeg', 0.85))
    return blob ?? file
  } catch {
    return file
  }
}

const csvCell = (v: string) => (/[",\n]/.test(v) ? `"${v.replace(/"/g, '""')}"` : v)
const toCsv = (cols: string[], rows: Record<string, string>[]) =>
  [cols.join(','), ...rows.map((r) => cols.map((c) => csvCell(r[c] ?? '')).join(','))].join('\n') + '\n'

/**
 * Path 3: a photo of the timetable / attendance report. The AI only reads it into a draft table; the student checks
 * and edits every cell, then the rows go through the normal import as a CSV file, so Java validates them like any upload.
 */
export function PhotoImport({ onDone, initialType }: { onDone: () => void; initialType?: string }) {
  const [type, setType] = useState(initialType && LABEL[initialType] ? initialType : 'auto')
  const [thumb, setThumb] = useState<string | null>(null)
  const [read, setRead] = useState<PhotoRead | null>(null)
  const [rows, setRows] = useState<Record<string, string>[]>([])
  const [check, setCheck] = useState<ImportResult | null>(null)
  const [append, setAppend] = useState(false)
  const camera = useRef<HTMLInputElement>(null)
  const gallery = useRef<HTMLInputElement>(null)

  const reading = useMutation({
    mutationFn: async (file: File) => readPhoto(await shrink(file), type),
    onSuccess: (r) => { setRead(r); setRows(r.rows); setCheck(null) },
  })
  const csvFile = () => new File([toCsv(read!.columns, rows)], `photo-${read!.type}.csv`, { type: 'text/csv' })
  const preview = useMutation({ mutationFn: () => autoImport([csvFile()], false, !append), onSuccess: (r) => setCheck(r[0] ?? null) })
  const save = useMutation({
    mutationFn: () => autoImport([csvFile()], true, !append),
    onSuccess: (r) => { setCheck(r[0] ?? null); if ((r[0]?.imported ?? 0) > 0) { onDone(); setRead(null); setRows([]); setThumb(null) } },
  })

  const take = (list: FileList | null) => {
    const f = list?.[0]
    if (!f) return
    if (thumb) URL.revokeObjectURL(thumb)
    setThumb(URL.createObjectURL(f))
    setRead(null)
    reading.mutate(f)
  }
  const edit = (i: number, c: string, v: string) => { setRows((rs) => rs.map((r, j) => (j === i ? { ...r, [c]: v } : r))); setCheck(null) }
  const cell = 'min-h-10 w-full min-w-24 rounded-sm border border-chalk/30 bg-board-dark/60 px-2 text-sm text-chalk focus:border-chalk-yellow focus:outline-none'

  return (
    <Panel>
      <div className="grid gap-4 md:grid-cols-[minmax(0,1fr)_auto] md:items-end">
        <label className="font-hand text-lg">What is in the photo?
          <select value={type} onChange={(e) => setType(e.target.value)}
            className="mt-1 block min-h-11 w-full rounded-sm border-2 border-chalk/40 bg-board-dark px-3 font-ui text-base text-chalk focus:border-chalk-yellow focus:outline-none">
            {TYPES.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        </label>
        <div className="flex flex-wrap gap-3">
          <Btn variant="main" onClick={() => camera.current?.click()} disabled={reading.isPending}>Take a photo</Btn>
          <Btn onClick={() => gallery.current?.click()} disabled={reading.isPending}>Choose a photo</Btn>
        </div>
      </div>
      <input ref={camera} type="file" accept="image/*" capture="environment" className="sr-only" onChange={(e) => { take(e.target.files); e.target.value = '' }} />
      <input ref={gallery} type="file" accept="image/jpeg,image/png,image/webp,image/*" className="sr-only" onChange={(e) => { take(e.target.files); e.target.value = '' }} />
      <p className="mt-3 text-sm text-chalk-dim">
        Timetable, attendance report from the portal, assignment list, grade card or internal marks sheet. A straight, well-lit photo reads best.
        The photo is sent to the AI to read and is not stored. Crop out your roll number if you like.
      </p>

      {thumb && (
        <div className="mt-4 flex flex-wrap items-start gap-4">
          <img src={thumb} alt="Your photo" className="max-h-40 rounded-sm border-2 border-chalk/30 object-contain" />
          {reading.isPending && <p className="font-hand text-lg text-chalk-dim">Reading your photo... this can take up to half a minute.</p>}
          {reading.error && <p className="max-w-md text-chalk-red" role="alert">{reading.error.message}</p>}
        </div>
      )}

      {read && (
        <div className="mt-5">
          <p className="font-hand text-lg">
            Read as <span className="text-chalk-yellow">{LABEL[read.type] ?? read.type}</span>: {rows.length} rows.{' '}
            <span className="text-chalk-dim">Read by AI from your photo, so check every cell against the photo before saving.</span>
          </p>
          {read.notes && <p className="mt-1 text-sm text-chalk-dim">Note from the reader: {read.notes}</p>}
          <div className="mt-3 max-h-[60vh] overflow-auto rounded-sm border border-chalk/20">
            <table className="w-full border-collapse text-left text-sm">
              <thead className="sticky top-0 bg-board-dark">
                <tr>{read.columns.map((c) => <th key={c} className="px-2 py-2 font-hand font-normal text-chalk-dim">{c}</th>)}<th className="w-10" /></tr>
              </thead>
              <tbody>
                {rows.map((r, i) => (
                  <tr key={i} className="border-t border-chalk/10">
                    {read.columns.map((c) => (
                      <td key={c} className="p-1">
                        <input aria-label={`Row ${i + 1} ${c}`} className={`${cell} ${!r[c] && check?.errors.some((e) => e.row === i + 2) ? 'border-chalk-red' : ''}`}
                          value={r[c] ?? ''} onChange={(e) => edit(i, c, e.target.value)} />
                      </td>
                    ))}
                    <td className="p-1 text-center">
                      <button aria-label={`Remove row ${i + 1}`} className="min-h-10 px-2 text-chalk-dim hover:text-chalk-red"
                        onClick={() => { setRows((rs) => rs.filter((_, j) => j !== i)); setCheck(null) }}>x</button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="mt-3 flex flex-wrap items-center gap-3">
            <Btn onClick={() => { setRows((rs) => [...rs, Object.fromEntries(read.columns.map((c) => [c, '']))]); setCheck(null) }}>Add a row</Btn>
            <label className="flex min-h-11 items-center gap-2 text-sm text-chalk-dim">
              <input type="checkbox" checked={append} onChange={(e) => { setAppend(e.target.checked); setCheck(null) }} className="h-5 w-5 accent-[#F1C84B]" />
              {read.type === 'grades' || read.type === 'marks'
                ? `Only add or update these rows. Leave this off to replace just the semesters in this photo: your other semesters stay.`
                : `Add to my existing ${LABEL[read.type]?.toLowerCase() ?? read.type} instead of replacing it`}
            </label>
          </div>
          {check && (
            <div className="mt-3">
              <p className={`font-hand text-lg ${check.errors.length ? 'text-chalk-red' : 'text-chalk-green'}`}>
                {check.imported ? `Saved ${check.imported} rows.` : `${check.valid} of ${check.rowsRead} rows look right.`}
              </p>
              <SubjectNotes notes={check.subjects} />
              {check.errors.slice(0, 6).map((e, k) => (
                <p key={k} className="text-sm text-chalk-red">Row {e.row - 1}{e.field ? ` (${e.field})` : ''}: {e.message}</p>
              ))}
            </div>
          )}
          {(preview.error || save.error) && <p className="mt-2 text-chalk-red" role="alert">{(preview.error ?? save.error)!.message}</p>}
          <div className="mt-4 flex flex-wrap gap-3">
            <Btn onClick={() => preview.mutate()} disabled={preview.isPending || rows.length === 0}>{preview.isPending ? 'Checking...' : 'Check these rows'}</Btn>
            <Btn variant="main" onClick={() => save.mutate()} disabled={save.isPending || !check || check.errors.length > 0 || check.valid === 0}>
              {save.isPending ? 'Saving...' : 'Looks right, save'}
            </Btn>
          </div>
          <p className="mt-2 text-sm text-chalk-dim">Nothing is saved until you press save. Every number you see later is worked out by CampusMate from these rows.</p>
        </div>
      )}
    </Panel>
  )
}
