import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { ApiFailure } from '../api/client'
import { chat, checkin, getBrief } from '../api/endpoints'
import type { ChatAction, ChatReply, Mood } from '../api/types'
import { MateFace } from '../components/ui'

type Line =
  | { who: 'me'; text: string }
  | { who: 'mate'; text: string; mood: Mood; reply?: ChatReply; typed?: boolean }
  | { who: 'note'; text: string }

const STARTERS = ['can I bunk tomorrow?', "what's pending?", "how's my attendance?", 'plan my days off']
const reduceMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches

/** Talk to Mate. Every number in a reply comes from Java; buttons only save when the student taps them. */
export default function ChatPanel({ compact = false, initialQuestion }: { compact?: boolean; initialQuestion?: string }) {
  const qc = useQueryClient()
  const brief = useQuery({ queryKey: ['brief'], queryFn: getBrief })
  const [lines, setLines] = useState<Line[]>([])
  const [input, setInput] = useState('')
  const lastQuestion = useRef<string | null>(null)
  const endRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (brief.data && lines.length === 0) {
      setLines([{ who: 'mate', text: `${brief.data.greeting} ${brief.data.verdict}`, mood: brief.data.mood }])
    }
  }, [brief.data, lines.length])

  const askedInitial = useRef(false)
  useEffect(() => {
    if (initialQuestion && brief.data && !askedInitial.current) {
      askedInitial.current = true
      send(initialQuestion)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [initialQuestion, brief.data])

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: reduceMotion() ? 'auto' : 'smooth', block: 'end' })
  }, [lines])

  const ask = useMutation({
    mutationFn: chat,
    onSuccess: (r) => setLines((l) => [...l, { who: 'mate', text: r.reply, mood: r.mood, reply: r, typed: false }]),
    onError: (e) => setLines((l) => [...l, { who: 'note', text: e instanceof ApiFailure ? e.message : 'Mate could not answer. Try again.' }]),
  })

  const mark = useMutation({
    mutationFn: (a: ChatAction) => checkin([a.entry]),
    onSuccess: (_r, a) => {
      setLines((l) => [...l, { who: 'note', text: `Saved: ${a.label}.` }])
      qc.invalidateQueries()
      const q = lastQuestion.current
      if (q) send(q, false)
    },
    onError: (e) => setLines((l) => [...l, { who: 'note', text: e instanceof Error ? e.message : 'Could not save that.' }]),
  })

  function send(text: string, show = true) {
    const t = text.trim()
    if (!t || ask.isPending) return
    if (show) setLines((l) => [...l, { who: 'me', text: t }])
    lastQuestion.current = /bunk|skip|miss|off|attendance|plan|safe/i.test(t) ? t : null
    setInput('')
    ask.mutate(t)
  }

  const latest = [...lines].reverse().find((l): l is Extract<Line, { who: 'mate' }> => l.who === 'mate')
  const chips = latest?.reply?.suggestions?.length ? latest.reply.suggestions : brief.data?.chips?.length ? brief.data.chips : STARTERS

  return (
    <div className={`flex min-h-0 flex-1 flex-col ${compact ? '' : 'h-[calc(100vh-12rem)] md:h-[calc(100vh-8rem)]'}`}>
      <div className="flex-1 space-y-4 overflow-y-auto px-4 py-4" aria-live="polite">
        {brief.isLoading && <p className="font-hand text-chalk-dim">Mate is reading your board...</p>}
        {lines.map((l, i) => {
          if (l.who === 'me') {
            return <div key={i} className="ml-auto w-fit max-w-[85%] rounded-sm bg-chalk px-4 py-2 text-board-dark">{l.text}</div>
          }
          if (l.who === 'note') {
            return <p key={i} className="text-center font-hand text-sm text-chalk-dim">{l.text}</p>
          }
          const isLast = l === latest
          return (
            <div key={i} className="flex items-start gap-3">
              <MateFace mood={l.mood} size={compact ? 40 : 48} />
              <div className="max-w-[88%]">
                <div className="chalk-panel px-4 py-3 font-hand text-lg leading-snug">
                  <Typed text={l.text} animate={isLast && l.typed === false} />
                </div>
                {l.reply && l.reply.toolsUsed.length > 0 && (
                  <p className="mt-1 text-xs text-chalk-dim">
                    {l.reply.mode === 'ai' ? 'AI words, ' : ''}numbers from: {l.reply.toolsUsed.join(', ')}
                  </p>
                )}
                {l.reply && l.reply.actions.length > 0 && isLast && (
                  <div className="mt-2 flex flex-wrap gap-2">
                    {l.reply.actions.map((a) => (
                      <button key={a.label + a.entry.status} disabled={mark.isPending} onClick={() => mark.mutate(a)}
                        className="min-h-11 rounded-sm border-2 border-chalk-yellow px-3 py-1.5 font-ui text-sm font-semibold text-chalk-yellow hover:bg-chalk-yellow hover:text-board-dark disabled:opacity-50">
                        {a.label}
                      </button>
                    ))}
                  </div>
                )}
              </div>
            </div>
          )
        })}
        {ask.isPending && (
          <div className="flex items-center gap-3 font-hand text-chalk-dim"><MateFace mood="neutral" size={40} /> Mate is working it out...</div>
        )}
        <div ref={endRef} />
      </div>

      <div className="border-t chalk-line px-4 pt-3 pb-4">
        <div className="mb-3 flex flex-wrap gap-2">
          {chips.slice(0, 4).map((c) => (
            <button key={c} onClick={() => send(c)}
              className="min-h-10 rounded-sm border border-chalk/50 px-3 py-1 font-hand text-base hover:border-chalk-yellow hover:text-chalk-yellow">
              /{c}
            </button>
          ))}
        </div>
        <form onSubmit={(e) => { e.preventDefault(); send(input) }} className="flex gap-2">
          <label htmlFor="mate-input" className="sr-only">Ask Mate</label>
          <input id="mate-input" value={input} onChange={(e) => setInput(e.target.value)} maxLength={500}
            placeholder="Ask Mate anything... can I take Monday off?"
            className="min-h-12 flex-1 rounded-sm border-2 border-chalk/40 bg-board-dark/60 px-4 font-ui text-base text-chalk placeholder:text-chalk-dim/70 focus:border-chalk-yellow focus:outline-none" />
          <button type="submit" disabled={!input.trim() || ask.isPending}
            className="min-h-12 rounded-sm bg-chalk-yellow px-5 font-ui font-semibold text-board-dark disabled:opacity-50">
            Send
          </button>
        </form>
      </div>
    </div>
  )
}

/** Writes Mate's reply out like chalk, letter by letter (instant when reduced motion is on). */
function Typed({ text, animate }: { text: string; animate: boolean }) {
  const [n, setN] = useState(animate && !reduceMotion() ? 0 : text.length)
  useEffect(() => {
    if (n >= text.length) return
    const id = window.setTimeout(() => setN((x) => Math.min(text.length, x + 2)), 14)
    return () => window.clearTimeout(id)
  }, [n, text.length])
  return <>{text.slice(0, n)}</>
}
