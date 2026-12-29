import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiFailure } from '../api/client'
import { chat, checkin, setLabCount, setLastWorkingDay, setTotals, undoTotals } from '../api/endpoints'
import type { ChatAction, ChatReply, ChatTurn } from '../api/types'
import { MateFace, fmtDate } from '../components/ui'

type Line =
  | { who: 'me'; text: string }
  | { who: 'mate'; text: string; reply: ChatReply }
  | { who: 'note'; text: string; retry?: string; undo?: Undo }
/** How to put back what a button saved, and what to say then. */
type Undo = { run: () => Promise<unknown>; said: string }

const OPENERS = ["Hey! What's up?", 'Hey, what do you need?', "Hi! How's it going?"]
const STARTERS = ['can I bunk tomorrow?', "what's due this week?", 'mera CGPA kitna hai?']
/** Tool names from the contract, in words a student uses. */
const SOURCE: Record<string, string> = {
  attendance_summary: 'attendance', safe_to_skip: 'attendance', what_if: 'attendance', attendance_history: 'attendance', pending_checkins: 'attendance',
  days_off: 'attendance and timetable', today_classes: 'timetable', week_timetable: 'timetable', timetable_day: 'timetable', holidays: 'holiday list',
  count_classes: 'timetable and holidays', semester_outlook: 'attendance and timetable',
  deadlines: 'deadlines', upcoming_exams: 'exams', gpa: 'grades', gpa_target: 'grades', cgpa_goal: 'grades', marks_needed: 'marks', marks_plan: 'marks', my_rules: 'college rules',
}
/** Longest message the API takes (contracts/API.md). */
const MAX_MESSAGE = 500
/** On a phone the Enter key makes a new line, as in other chat apps; the button sends. */
const touchOnly = () => window.matchMedia('(hover: none) and (pointer: coarse)').matches
const reduceMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches

function savedText(a: ChatAction) {
  switch (a.type) {
    case 'CHECKIN': return a.label.replace(/^Mark /, '')
    case 'TOTALS': return `${a.totals.subjectName} is ${a.totals.attended}/${a.totals.total}`
    case 'LAST_DAY': return `last working day is ${fmtDate(a.lastDay.date)}`
    case 'LAB_COUNT': return `one ${a.labCount.subjectName} lab counts as ${a.labCount.countsAs}`
  }
}
/** Two possible totals for one subject: after one is saved, the other button goes too. */
const sameThing = (a: ChatAction, b: ChatAction) => a.type === 'TOTALS' && b.type === 'TOTALS' && a.totals.subjectCode === b.totals.subjectCode

function sources(tools: string[]) {
  return [...new Set(tools.map((t) => SOURCE[t]).filter(Boolean))].join(', ')
}

/** Mate only knows what is in the open chat: the last few messages go along with each question. */
function historyOf(lines: Line[]): ChatTurn[] {
  return lines.flatMap((l): ChatTurn[] => (l.who === 'note' ? [] : [{ role: l.who, text: l.text.slice(0, 1000) }])).slice(-8)
}

/** Talk to Mate. Every number in a reply comes from Java; buttons only save when the student taps them. */
export default function ChatPanel({ compact = false, initialQuestion }: { compact?: boolean; initialQuestion?: string }) {
  const qc = useQueryClient()
  const [opener] = useState(() => OPENERS[Math.floor(Math.random() * OPENERS.length)])
  const [lines, setLines] = useState<Line[]>([])
  const [tapped, setTapped] = useState<ChatAction[]>([])
  const [input, setInput] = useState('')
  const [chatId, setChatId] = useState(0)
  const chatNow = useRef(0)
  const endRef = useRef<HTMLDivElement>(null)
  const boxRef = useRef<HTMLTextAreaElement>(null)

  // The box grows with the text, up to the max height in its classes; after that it scrolls.
  useLayoutEffect(() => {
    const box = boxRef.current
    if (!box) return
    box.style.height = 'auto'
    box.style.height = `${box.scrollHeight}px`
  }, [input])

  const add = (l: Line) => setLines((all) => [...all, l])

  const ask = useMutation({
    mutationFn: (q: { message: string; history: ChatTurn[]; chat: number }) => chat({ message: q.message, history: q.history }),
    // An answer to a chat that was cleared meanwhile is dropped.
    onSuccess: (r, q) => { if (q.chat === chatNow.current) add({ who: 'mate', text: r.reply, reply: r }) },
    onError: (e, q) => {
      if (q.chat === chatNow.current) add({ who: 'note', text: e instanceof ApiFailure ? e.message : 'Mate could not answer.', retry: q.message })
    },
  })

  const mark = useMutation({
    mutationFn: async (a: ChatAction): Promise<Undo | undefined> => {
      switch (a.type) {
        case 'CHECKIN':
          await checkin([a.entry])
          return undefined
        case 'TOTALS': {
          const t = a.totals, { previous, saved } = await setTotals(t)
          return { run: () => undoTotals({ subjectCode: t.subjectCode, saved, previous }), said: `${t.subjectName} is ${t.was ? `back at ${t.was.attended}/${t.was.total}` : 'without attendance again'}` }
        }
        case 'LAST_DAY': {
          const d = a.lastDay
          await setLastWorkingDay(d.date)
          return { run: () => setLastWorkingDay(d.was), said: d.was ? `last working day is ${fmtDate(d.was)} again` : 'no last working day is saved' }
        }
        case 'LAB_COUNT': {
          const l = a.labCount
          await setLabCount(l.subjectCode, l.countsAs)
          return { run: () => setLabCount(l.subjectCode, l.was), said: `one ${l.subjectName} lab counts as ${l.was} again` }
        }
      }
    },
    onSuccess: (undo, a) => {
      setTapped((all) => [...all, a])
      add({ who: 'note', text: `Saved: ${savedText(a)}.`, undo })
      qc.invalidateQueries()
    },
    onError: (e) => add({ who: 'note', text: e instanceof Error ? e.message : 'Could not save that.' }),
  })

  const putBack = useMutation({
    mutationFn: (u: Undo) => u.run(),
    onSuccess: (_r, u) => {
      setLines((all) => [...all.map((l) => (l.who === 'note' && l.undo === u ? { ...l, undo: undefined } : l)), { who: 'note', text: `Undone: ${u.said}.` }])
      qc.invalidateQueries()
    },
    onError: (e) => add({ who: 'note', text: e instanceof Error ? e.message : 'Could not undo that.' }),
  })

  function send(text: string, again = false) {
    const message = text.trim()
    if (!message || ask.isPending) return
    let before = lines
    if (again) { // drop the error and the question it belongs to, then ask once more
      const at = lines.map((l) => l.who === 'me' && l.text === message).lastIndexOf(true)
      before = lines.slice(0, at)
    }
    setLines([...before, { who: 'me', text: message }])
    setInput('')
    ask.mutate({ message, history: historyOf(before), chat: chatNow.current })
  }

  function clear() {
    chatNow.current += 1
    setChatId(chatNow.current)
    setLines([])
    setTapped([])
    ask.reset()
  }

  const askedInitial = useRef(false)
  useEffect(() => {
    if (initialQuestion && !askedInitial.current) {
      askedInitial.current = true
      send(initialQuestion)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialQuestion])

  useEffect(() => {
    if (lines.length) endRef.current?.scrollIntoView({ behavior: reduceMotion() ? 'auto' : 'smooth', block: 'end' })
  }, [lines, ask.isPending])

  const last = lines[lines.length - 1]
  const lastMine = lines.findLastIndex((l) => l.who === 'me')
  const lastReply = lines.findLast((l) => l.who === 'mate')
  const chips = lines.length === 0 ? STARTERS : last?.who === 'mate' ? last.reply.suggestions.slice(0, 2) : []

  return (
    <div className="flex min-h-0 flex-1 flex-col">
      <div key={chatId} className="flex-1 space-y-4 overflow-y-auto px-4 py-4" aria-live="polite">
        <MateSays text={opener} mood="chill" compact={compact} />
        {lines.map((l, i) => {
          if (l.who === 'me') {
            return <p key={i} className="mate-in ml-auto w-fit max-w-[85%] rounded-lg rounded-br-none bg-chalk px-4 py-2 break-words whitespace-pre-wrap text-board-dark">{l.text}</p>
          }
          if (l.who === 'note') {
            return (
              <p key={i} className="text-center font-hand text-base text-chalk-dim">
                {l.text}
                {l.undo && <button disabled={putBack.isPending} onClick={() => putBack.mutate(l.undo!)} className="ml-2 min-h-10 px-2 font-semibold text-chalk-yellow underline disabled:opacity-50">Undo</button>}
                {l.retry && l === last && <button onClick={() => send(l.retry!, true)} className="ml-2 min-h-10 px-2 font-semibold text-chalk-yellow underline">Try again</button>}
              </p>
            )
          }
          const from = sources(l.reply.toolsUsed)
          // Two subjects give two buttons: the second one stays after the first tap, until the next question.
          const buttons = i > lastMine ? l.reply.actions.filter((a) => !tapped.some((t) => t === a || sameThing(t, a))) : []
          return (
            <MateSays key={i} text={l.text} mood={l.reply.mood} compact={compact}>
              {buttons.length > 0 && (
                <div className="mt-2 flex flex-wrap gap-2">
                  {buttons.map((a) => (
                    <button key={a.label} disabled={mark.isPending} onClick={() => mark.mutate(a)}
                      className="min-h-11 rounded-sm border-2 border-chalk-yellow px-3 py-1.5 font-ui text-sm font-semibold text-chalk-yellow hover:bg-chalk-yellow hover:text-board-dark disabled:opacity-50">
                      {a.label}
                    </button>
                  ))}
                </div>
              )}
              {l.reply.note && (
                <p className="mt-1 text-sm text-chalk-dim">{l.reply.note} <Link to="/app" className="text-chalk-yellow underline">Mark on Today</Link></p>
              )}
              {from && <p className="mt-1 text-xs text-chalk-dim">From your {from}</p>}
            </MateSays>
          )
        })}
        {ask.isPending && (
          <div className="flex items-center gap-3" role="status">
            <MateFace mood="neutral" size={compact ? 36 : 44} />
            <span className="sr-only">Mate is typing</span>
            <span aria-hidden="true" className="mate-dots chalk-panel flex gap-1.5 px-4 py-4"><i /><i /><i /></span>
          </div>
        )}
        <div ref={endRef} />
      </div>

      <div className="border-t chalk-line px-4 pt-3 pb-4">
        {lastReply?.reply.mode === 'rules' && <p className="mb-2 text-xs text-chalk-yellow">Basic mode: the AI is not available right now, so answers are simpler.</p>}
        {chips.length > 0 && !ask.isPending && (
          <div className="mb-3 flex flex-wrap gap-2">
            {chips.map((c) => (
              <button key={c} onClick={() => send(c)}
                className="min-h-10 rounded-full border border-chalk/40 px-4 py-1 font-hand text-base hover:border-chalk-yellow hover:text-chalk-yellow">
                {c}
              </button>
            ))}
          </div>
        )}
        <form onSubmit={(e) => { e.preventDefault(); send(input) }}
          className="rounded-lg border-2 border-chalk/40 bg-board-dark/60 focus-within:border-chalk-yellow">
          <label htmlFor="mate-input" className="sr-only">Message Mate</label>
          <textarea id="mate-input" ref={boxRef} rows={1} value={input} onChange={(e) => setInput(e.target.value)} maxLength={MAX_MESSAGE} autoComplete="off"
            onKeyDown={(e) => {
              if (e.key !== 'Enter' || e.shiftKey || e.nativeEvent.isComposing || touchOnly()) return
              e.preventDefault()
              send(input)
            }}
            placeholder="Message Mate"
            className="block max-h-[min(15rem,35dvh)] min-h-12 w-full resize-none overflow-y-auto bg-transparent px-4 pt-3 pb-1 font-ui text-base leading-normal text-chalk placeholder:text-chalk-dim/70 outline-none!" />
          <div className="flex items-center justify-between gap-3 px-2 pb-2 pl-4 text-xs text-chalk-dim">
            {input.length >= MAX_MESSAGE - 100
              ? <span role="status" className={input.length >= MAX_MESSAGE ? 'text-chalk-yellow' : ''}>{input.length} of {MAX_MESSAGE} letters</span>
              : <span className="pointer-coarse:invisible">Shift + Enter for a new line</span>}
            <button type="submit" disabled={!input.trim() || ask.isPending}
              className="min-h-11 rounded-sm bg-chalk-yellow px-5 font-ui text-base font-semibold text-board-dark disabled:opacity-50">
              Send
            </button>
          </div>
        </form>
        <div className="mt-2 flex items-start justify-between gap-3 text-xs text-chalk-dim">
          <p>To answer, your message and the data it needs go to Groq, an AI service. Confirm numbers on the official portal.</p>
          {lines.length > 0 && <button onClick={clear} className="-my-2 min-h-10 shrink-0 px-1 underline hover:text-chalk-yellow">Clear chat</button>}
        </div>
      </div>
    </div>
  )
}

function MateSays({ text, mood, compact, children }: { text: string; mood: ChatReply['mood']; compact: boolean; children?: React.ReactNode }) {
  return (
    <div className="mate-in flex items-start gap-3">
      <MateFace mood={mood} size={compact ? 36 : 44} />
      <div className="max-w-[85%] min-w-0">
        <p className="chalk-panel w-fit px-4 py-2.5 font-hand text-lg leading-snug break-words whitespace-pre-line">{text}</p>
        {children}
      </div>
    </div>
  )
}
