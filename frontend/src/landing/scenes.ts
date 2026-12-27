import type { Draw } from './dust'

/** What gets written on the board. Every number here is the sample student's (31 of 40 in DBMS), as computed by the Java tests. */
export const CHALK = '#EDE6D3', YELLOW = '#F1C84B', RED = '#E8806F'
const font = (px: number) => `700 ${px}px Kalam`
export const loadChalkFont = () => Promise.all([font(80), '400 40px Kalam'].map((f) => document.fonts.load(f)))

type Ctx = CanvasRenderingContext2D
/** Where the drawing goes: right side on a laptop, upper part on a phone. The copy takes the rest. */
export const artBox = (w: number, h: number) => w < 900
  ? { x: w * 0.06, y: h * 0.12, w: w * 0.88, h: h * 0.44 }
  : { x: w * 0.42, y: h * 0.13, w: w * 0.53, h: h * 0.68 }

function fit(c: Ctx, text: string, maxW: number, maxPx: number) {
  c.font = font(100); c.wordSpacing = '-14px'
  const px = Math.min(maxPx, (maxW / c.measureText(text).width) * 100)
  c.font = font(px); c.wordSpacing = `${-px * 0.14}px`
  return px
}
/** A line drawn by hand: a little bowed and never quite straight. */
function stroke(c: Ctx, pts: number[], width: number, color: string) {
  c.strokeStyle = color; c.lineWidth = width; c.lineCap = c.lineJoin = 'round'
  c.beginPath(); c.moveTo(pts[0], pts[1])
  for (let i = 2; i < pts.length; i += 2) {
    const x0 = pts[i - 2], y0 = pts[i - 1], x = pts[i], y = pts[i + 1], b = Math.hypot(x - x0, y - y0) * 0.025
    c.quadraticCurveTo((x0 + x) / 2 + b, (y0 + y) / 2 - b, x, y)
  }
  c.stroke()
}
function loop(c: Ctx, x: number, y: number, rx: number, ry: number, width: number, color: string) {
  c.strokeStyle = color; c.lineWidth = width; c.lineCap = 'round'; c.beginPath()
  for (let a = -0.5; a < 6.5; a += 0.1) { const k = 1 + a * 0.018; c.lineTo(x + Math.cos(a) * rx * k, y + Math.sin(a) * ry * k) }
  c.stroke()
}

const lines = (rows: [string, string][], wide: boolean, w: number, h: number, c: Ctx, top: number, size: number, lead = 0.98) => {
  let px = size
  for (const [t] of rows) px = Math.min(px, fit(c, t, wide ? w * 0.84 : w * 0.88, size))
  c.font = font(px); c.wordSpacing = `${-px * 0.14}px`; c.textBaseline = 'alphabetic'
  rows.forEach(([t, color], i) => { c.fillStyle = color; c.fillText(t, w * 0.06, h * top + px * (0.8 + i * lead)) })
  return px
}

/** The three questions the headline goes through. Laptop: two lines, the second one short so the pitch fits beside it. */
const ask = (wideRows: string[], rows: string[], lead = 0.98): Draw => (c, w, h) => {
  const wide = w >= 900, use = wide ? wideRows : rows, top = wide ? 0.15 : 0.11
  const last = fit(c, use[use.length - 1], w * (wide ? 0.545 : 0.88), h * (wide ? 0.37 : 0.165)), gap = wide ? 0.98 : lead
  const px = lines(use.map((t) => [t, CHALK]), wide, w, h, c, top, last, gap)
  const y = h * top + px * (0.8 + gap * (use.length - 1)), end = w * 0.06 + c.measureText(use[use.length - 1]).width
  stroke(c, [w * 0.065, y + px * 0.2, end * 0.98, y + px * 0.13, w * 0.12, y + px * 0.27], px * 0.05, YELLOW)
}
export const hero = ask(['Can I bunk', 'today?'], ['Can I', 'bunk', 'today?'])
export const heroGpa = ask(["What's my", 'CGPA?'], ["What's", 'my', 'CGPA?'], 1.13)
export const heroDue = ask(["What's due", 'Friday?'], ["What's", 'due', 'Friday?'])

const MISSED = new Set([4, 9, 13, 18, 22, 27, 30, 35, 38])
export const marks: Draw = (c, w, h) => {
  const b = artBox(w, h), cw = b.w / 8, rh = b.h / 5, r = Math.min(cw, rh) * 0.33
  for (let i = 0; i < 40; i++) {
    const x = b.x + ((i % 8) + 0.5) * cw + Math.sin(i * 7.3) * cw * 0.06, y = b.y + (((i / 8) | 0) + 0.5) * rh + Math.cos(i * 4.1) * rh * 0.06
    if (MISSED.has(i)) { stroke(c, [x - r * 0.7, y - r * 0.7, x + r * 0.7, y + r * 0.7], r * 0.24, RED); stroke(c, [x + r * 0.7, y - r * 0.7, x - r * 0.7, y + r * 0.7], r * 0.24, RED) }
    else stroke(c, [x - r * 0.85, y, x - r * 0.25, y + r * 0.7, x + r, y - r * 0.8], r * 0.24, CHALK)
  }
}

export const one: Draw = (c, w, h) => {
  const b = artBox(w, h), px = Math.min(b.h * 1.16, b.w * 0.95)
  c.fillStyle = YELLOW; c.font = font(px); const one = c.measureText('1').width
  c.fillText('1', b.x, b.y + b.h * 0.5 + px * 0.34)
  const s = fit(c, 'bunk', b.w - one * 1.25, b.h * 0.4); c.fillStyle = CHALK
  c.fillText('bunk', b.x + one * 1.15, b.y + b.h * 0.5); c.fillText('left', b.x + one * 1.15, b.y + b.h * 0.5 + s * 0.88)
}

export const month: Draw = (c, w, h) => {
  const b = artBox(w, h), cw = b.w / 7, rh = b.h / 6, px = Math.min(cw, rh) * 0.52
  c.textAlign = 'center'; c.fillStyle = CHALK; c.font = font(px * 1.25); c.fillText('February', b.x + b.w / 2, b.y + rh * 0.62)
  stroke(c, [b.x, b.y + rh * 1.72, b.x + b.w, b.y + rh * 1.7], px * 0.08, CHALK)
  c.font = font(px * 0.62); [...'MTWTFSS'].forEach((d, i) => c.fillText(d, b.x + (i + 0.5) * cw, b.y + rh * 1.5))
  c.font = font(px)
  for (let d = 1; d <= 28; d++) {
    const col = (d - 1) % 7, x = b.x + (col + 0.5) * cw, y = b.y + rh * (2.36 + ((d - 1) / 7 | 0) * 1.02), free = d === 12 || d === 22
    c.fillStyle = free ? YELLOW : CHALK; c.globalAlpha = 1; c.fillText(String(d), x, y + px * 0.33)
    if (free) loop(c, x, y, px * 0.86, px * 0.68, px * 0.09, YELLOW)
  }
}

/** The road from 8.14 to 8.5, semester by semester: projectedCgpa from the backend's target plan for the sample student. */
export const gpa: Draw = (c, w, h) => {
  const b = artBox(w, h), road = [8.14, 8.3, 8.38, 8.43, 8.46, 8.48, 8.5], s = Math.min(b.w / 9, b.h / 6)
  const X = (i: number) => b.x + s * 0.5 + (i / 6) * (b.w - s * 1.5), Y = (v: number) => b.y + b.h * 0.8 - ((v - 8.14) / 0.36) * b.h * 0.42
  stroke(c, [b.x, b.y + b.h * 0.91, b.x + b.w, b.y + b.h * 0.905], s * 0.07, CHALK)
  for (let x = b.x; x < b.x + b.w - 8; x += b.w / 18) stroke(c, [x, Y(8.5), x + b.w / 32, Y(8.5) - 1], s * 0.06, YELLOW)
  stroke(c, road.flatMap((v, i) => [X(i), Y(v)]), s * 0.13, CHALK)
  c.textAlign = 'center'
  road.forEach((v, i) => {
    c.fillStyle = i === 6 ? YELLOW : CHALK; c.beginPath(); c.arc(X(i), Y(v), s * (i === 6 ? 0.24 : 0.17), 0, 7); c.fill()
    c.fillStyle = CHALK; c.font = font(Math.max(17, s * 0.42)); c.fillText(i ? `${i + 2}` : 'Sem 2', X(i) + (i ? 0 : s * 0.12), b.y + b.h)
  })
  c.textAlign = 'left'; c.font = font(s * 1.6); c.fillText('8.14', X(1) + s * 0.35, b.y + b.h * 0.84)
  c.fillStyle = YELLOW; c.textAlign = 'right'; c.fillText('8.5', b.x + b.w, Y(8.5) - s * 0.5)
}

/** Written the way a teacher writes marks on an answer sheet. */
export const examMarks: Draw = (c, w, h) => {
  const b = artBox(w, h), k = Math.min(b.h * 0.94, b.w / 1.56), x = b.x + (b.w - k * 1.52) / 2 + k * 0.49, y = b.y + b.h / 2
  c.textAlign = 'center'; c.fillStyle = CHALK; c.font = font(k * 0.42)
  c.fillText('75', x, y - k * 0.06); c.fillText('100', x, y + k * 0.36)
  stroke(c, [x - k * 0.3, y + k * 0.015, x + k * 0.31, y - k * 0.005], k * 0.03, CHALK)
  loop(c, x, y, k * 0.44, k * 0.46, k * 0.022, YELLOW)
  c.fillStyle = YELLOW; c.textAlign = 'left'; c.font = font(k * 0.36); c.fillText('A+', x + k * 0.54, y + k * 0.12)
}

/** The sample student's next deadlines and exam, soonest first. */
export const due: Draw = (c, w, h) => {
  const b = artBox(w, h), rows = [['Java lab record', '5 days'], ['OS assignment', '7 days'], ['DBMS mid-sem', '24 days']], rh = b.h / 3
  c.font = font(100); const widest = Math.max(...rows.map(([t, d]) => c.measureText(t).width + c.measureText(d).width)) / 100
  const px = Math.min(rh * 0.42, b.w / (widest + 1.55)), q = px * 0.62
  rows.forEach(([t, d], i) => {
    const y = b.y + rh * (i + 0.5)
    stroke(c, [b.x + q * 0.2, y - q / 2, b.x + q * 1.2, y - q * 0.52, b.x + q * 1.18, y + q / 2, b.x + q * 0.17, y + q * 0.48, b.x + q * 0.2, y - q / 2], px * 0.075, CHALK)
    c.font = font(px); c.fillStyle = CHALK; c.textAlign = 'left'; c.fillText(t, b.x + q * 1.75, y + px * 0.32)
    c.fillStyle = YELLOW; c.textAlign = 'right'; c.fillText(d, b.x + b.w, y + px * 0.32)
  })
}

/** Mate's face: MateFace from the app, with messier hair because it is seen this large. */
export const mate: Draw = (c, w, h) => {
  const b = artBox(w, h), k = Math.min(b.w, b.h) / 48
  c.translate(b.x + b.w / 2 - 32 * k, b.y + b.h / 2 - 32 * k); c.scale(k, k)
  c.lineCap = c.lineJoin = 'round'; c.lineWidth = 1.5; c.strokeStyle = c.fillStyle = CHALK
  c.beginPath(); c.arc(32, 33, 21, 0, 7); c.stroke()
  c.fill(new Path2D('M11.5 30 Q10 17 20 11 L19 7.5 L26 9 L29 5.5 L34 9 L41 6.5 L42 11 Q53 15 52.5 30 L47 20.5 L43 25 L37 18.5 L32 24 L26 18.5 L20 25 L17 21 Z'))
  for (const d of ['M20 28 L27 27', 'M37 27 L44 28']) c.stroke(new Path2D(d))
  for (const x of [24, 40]) { c.beginPath(); c.arc(x, 33, 2, 0, 7); c.fill() }
  c.strokeStyle = YELLOW; c.lineWidth = 1.9; c.stroke(new Path2D('M21 40 Q32 51 43 40'))
}

export const end: Draw = (c, w, h) => {
  if (w >= 900) lines([['See you in class.', CHALK], ['Or not.', YELLOW]], true, w, h, c, 0.14, h * 0.3)
  else lines([['See you', CHALK], ['in class.', CHALK], ['Or not.', YELLOW]], false, w, h, c, 0.11, h * 0.15)
}

/** One line in the middle of the board, for the roll call. */
export const say = (text: string, color = CHALK): Draw => (c, w, h) => {
  const px = fit(c, text, w * 0.84, Math.min(h * 0.3, 260))
  c.fillStyle = color; c.textAlign = 'center'; c.fillText(text, w / 2, h * 0.46 + px * 0.33)
}

/** An old board: duster strokes and half-erased writing under everything. Painted once. */
export function paintBoard(el: HTMLCanvasElement) {
  const w = (el.width = el.clientWidth), h = (el.height = el.clientHeight), c = el.getContext('2d')!
  const g = c.createRadialGradient(w * 0.3, h * 0.15, 0, w * 0.45, h * 0.4, Math.max(w, h) * 0.85)
  g.addColorStop(0, '#2f5143'); g.addColorStop(0.5, '#234035'); g.addColorStop(1, '#152820')
  c.fillStyle = g; c.fillRect(0, 0, w, h)
  let seed = 7; const r = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647 }
  c.save(); c.filter = 'blur(2.2px)'; c.fillStyle = CHALK
  const old = ['31 / 40', 'Unit 3', 'x² + 2x − 8 = 0', 'SELECT * FROM students', 'Test on Friday', 'P  P  A  P  P  A', 'Roll no. 21', 'lab record due', '75%', 'f(x) = ∫ x dx', 'deadlock: 4 conditions', 'Q. 5 marks each']
  for (let i = 0; i < (w < 900 ? 8 : 20); i++) { c.save(); c.globalAlpha = 0.018 + r() * 0.03; c.translate(r() * w * 0.95, h * (0.08 + r() * 0.85)); c.rotate((r() - 0.5) * 0.09); c.font = `400 ${24 + r() * 34}px Kalam`; c.fillText(old[i % old.length], 0, 0); c.restore() }
  c.restore()
  c.save(); c.filter = 'blur(7px)'; c.strokeStyle = CHALK; c.lineCap = 'butt'
  for (let i = 0; i < 46; i++) {
    c.globalAlpha = 0.008 + r() * 0.017; c.lineWidth = 50 + r() * 80
    const x = r() * w, y = r() * h, l = 160 + r() * 420, a = (r() - 0.5) * 0.9
    c.beginPath(); c.moveTo(x, y); c.quadraticCurveTo(x + (l / 2) * Math.cos(a), y + (l / 2) * Math.sin(a) - 50 - r() * 60, x + l * Math.cos(a), y + l * Math.sin(a)); c.stroke()
  }
  c.restore()
  for (let i = 0; i < w * h * 0.012; i++) { c.fillStyle = r() > 0.5 ? '#fff' : '#000'; c.globalAlpha = 0.03 + r() * 0.03; c.fillRect(r() * w, r() * h, 1, 1 + r() * 2) }
}
