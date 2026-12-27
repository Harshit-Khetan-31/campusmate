import { useEffect, useRef, useState } from 'react'
import { onWaking } from '../api/client'
import { createDust } from '../landing/dust'
import { CHALK, RED, YELLOW, loadChalkFont, paintBoard, say } from '../landing/scenes'
import './rollcall.css'

const CALLS: [string, string][] = [
  ['Roll no. 21?', CHALK], ['Present!', YELLOW], ['Roll no. 22?', CHALK], ['Proxy...', RED], ['Assignment?', CHALK], ['Kal pakka!', YELLOW],
]
const HOLD = 0.75, WIPE = 0.6

/** Loading is a roll call written in chalk. When the page is ready, the chalk bursts off the board and the page is there. */
function RollCall({ ready, slow, onGone }: { ready: boolean; slow: boolean; onGone: () => void }) {
  const box = useRef<HTMLDivElement>(null), board = useRef<HTMLCanvasElement>(null), chalk = useRef<HTMLCanvasElement>(null)
  const isReady = useRef(ready), gone = useRef(onGone)
  useEffect(() => { isReady.current = ready; gone.current = onGone })
  const [plain, setPlain] = useState(false)

  useEffect(() => {
    const still = matchMedia('(prefers-reduced-motion: reduce)').matches, dust = still ? null : createDust(chalk.current!)
    if (!dust) { setPlain(true); return }
    let raf = 0, alive = true, prev = 0, t = 0, out = 0
    const frame = (now: number) => {
      if (!box.current) return
      const dt = Math.min(0.05, (now - (prev || now)) / 1000); prev = now
      if (!out || t % (HOLD + WIPE) > HOLD) t += dt
      if (isReady.current) out += dt
      const i = Math.floor(t / (HOLD + WIPE)), f = t - i * (HOLD + WIPE), n = CALLS.length, burst = Math.min(1, out / 0.75)
      dust.render(i % n, (i + 1) % n, Math.min(1, Math.max(0, (f - HOLD) / WIPE)), i % 2 ? -1 : 1, now / 1000, dt, burst)
      box.current.style.setProperty('--out', String(burst))
      if (burst >= 1) { gone.current(); return }
      raf = requestAnimationFrame(frame)
    }
    loadChalkFont().finally(() => {
      if (!alive) return
      if (isReady.current) { gone.current(); return } // the page won the race: no need to start
      paintBoard(board.current!); dust.build(CALLS.map(([w, c]) => say(w, c))); raf = requestAnimationFrame(frame)
    })
    return () => { alive = false; cancelAnimationFrame(raf); dust.destroy() }
  }, [])
  useEffect(() => { if (plain && ready) gone.current() }, [plain, ready])

  return (
    <div ref={box} className={ready ? 'rc rc-out' : 'rc'} role="status">
      <canvas ref={board} aria-hidden="true" />
      <canvas ref={chalk} aria-hidden="true" />
      {plain && <b>Taking attendance...</b>}
      <p>{slow ? <>The server is still asleep in its hostel room. Someone has gone to wake it up.<br />This can take a minute or two.</> : 'Class is about to start'}</p>
    </div>
  )
}

/* Who is waiting right now. Two cases take the whole screen: a page file still downloading, and a sleeping server while there
   is nothing on the page to read. Otherwise the small WakeBanner is enough. */
let pages = 0, empty = 0
const listeners = new Set<() => void>()
const tell = () => listeners.forEach((l) => l())

/** For the whole-page loading state (Suspense): starts the roll call if the page takes more than a moment. */
export function PageLoading() {
  useEffect(() => { pages++; tell(); return () => { pages--; tell() } }, [])
  return <p className="sr-only" role="status">Loading the page</p>
}

/** Say that the student has nothing to read until the server answers. */
export function useNothingToShow(waiting = true) {
  useEffect(() => { if (!waiting) return; empty++; tell(); return () => { empty--; tell() } }, [waiting])
}

type Show = '' | 'page' | 'slow'
export function RollCallScreen({ onShow }: { onShow: (shown: boolean) => void }) {
  const [want, setWant] = useState<Show>(''), [shown, setShown] = useState<Show>(''), [run, setRun] = useState(0)
  useEffect(() => {
    let waking = false, timer = 0
    const start = (s: Show) => {
      sessionStorage.setItem('cm.roll', '1') // the homepage then skips its own short roll call
      setWant(s); setShown(s); setRun((n) => n + 1); onShow(true)
    }
    let now: Show = ''
    const look = () => {
      clearTimeout(timer)
      const next: Show = waking && empty ? 'slow' : pages ? 'page' : ''
      if (next === now) return
      if (next === 'page') timer = window.setTimeout(() => { now = next; start(next) }, 400)
      else { now = next; if (next) start(next); else setWant('') }
    }
    listeners.add(look)
    const stop = onWaking((w) => { waking = w; look() })
    look()
    return () => { listeners.delete(look); stop(); clearTimeout(timer) }
  }, [onShow])
  return shown ? <RollCall key={run} ready={!want} slow={shown === 'slow'} onGone={() => { setShown(''); onShow(false) }} /> : null
}
