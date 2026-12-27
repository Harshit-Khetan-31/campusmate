import { AnimatePresence } from 'motion/react'
import * as m from 'motion/react-m'
import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'

type Message = { id: number; text: string; undo?: () => void }
const Ctx = createContext<(text: string, undo?: () => void) => void>(() => undefined)

/** Short confirmation at the bottom of the screen, with an optional Undo. A new message replaces the old one. */
export const useToast = () => useContext(Ctx)

export function ToastProvider({ children }: { children: ReactNode }) {
  const [msg, setMsg] = useState<Message | null>(null)
  const show = useCallback((text: string, undo?: () => void) => setMsg({ id: Date.now(), text, undo }), [])
  useEffect(() => {
    if (!msg) return
    const t = setTimeout(() => setMsg(null), msg.undo ? 8000 : 4000) // longer when there is something to undo
    return () => clearTimeout(t)
  }, [msg])
  return (
    <Ctx value={show}>
      {children}
      <div role="status" className="pointer-events-none fixed inset-x-3 bottom-24 z-30 flex justify-center md:bottom-8">
        <AnimatePresence mode="popLayout">
          {msg && (
            <m.div key={msg.id} initial={{ opacity: 0, y: 24 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: 12 }} transition={{ duration: 0.2 }}
              className="pointer-events-auto flex min-h-12 items-center gap-2 rounded-sm bg-chalk pl-4 text-board-dark shadow-xl">
              <span className={msg.undo ? '' : 'pr-4'}>{msg.text}</span>
              {msg.undo && (
                <button onClick={() => { msg.undo?.(); setMsg(null) }} className="min-h-12 px-4 font-semibold underline underline-offset-4">Undo</button>
              )}
            </m.div>
          )}
        </AnimatePresence>
      </div>
    </Ctx>
  )
}
