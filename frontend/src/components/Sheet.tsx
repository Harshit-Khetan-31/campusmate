import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Icon } from './icons'

/** A panel over the page (from the side or the bottom). Mount it to open it, unmount it in onClose. */
export function Sheet({ title, side = 'side', onClose, children }: { title: string; side?: 'side' | 'bottom'; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const [before] = useState(() => document.activeElement) // the button that opened it gets the focus back
  useEffect(() => {
    const d = ref.current
    if (d && !d.open) d.showModal()
    return () => { if (before instanceof HTMLElement) before.focus() }
  }, [before])
  return (
    <dialog ref={ref} aria-label={title} onClose={onClose} onClick={(e) => { if (e.target === ref.current) onClose() }}
      className={`sheet ${side === 'side' ? 'sheet-side' : 'sheet-bottom'}`}>
      <div className="flex h-full flex-col">
        <div className="flex items-center justify-between border-b chalk-line py-2 pr-2 pl-5">
          <span className="font-hand text-2xl font-bold">{title}</span>
          <button onClick={onClose} aria-label="Close" className="grid size-11 place-items-center text-chalk-dim hover:text-chalk"><Icon name="close" /></button>
        </div>
        {children}
      </div>
    </dialog>
  )
}
