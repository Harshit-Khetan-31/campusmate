import type { AttendanceSummary, SubjectAttendance } from '../api/types'
import { statusText, zoneRisk, zoneText } from './ui'

// Words and colours for one subject. Every number is Java's; nothing is worked out here.

export const subjectRisk = (s: SubjectAttendance) => (s.zone ? zoneRisk(s.zone) : s.status === 'DANGER' ? 0 : s.status === 'WARNING' ? 1 : s.status === 'SAFE' ? 2 : 3)
export const subjectTone = (s: SubjectAttendance) => (s.zone ? zoneText(s.zone) : statusText(s.status))
/** The same colours for text and bars on paper. */
export const inkTone = (s: SubjectAttendance) => ['text-ink-red', 'text-ink-amber', 'text-ink-green', 'text-ink-dim'][subjectRisk(s)]
export const barTone = (s: SubjectAttendance) => ['text-[#b8452f]', 'text-[#c08a14]', 'text-[#55823f]', 'text-ink-dim'][subjectRisk(s)]

/** Most urgent first. */
export const byRisk = (a: SubjectAttendance, b: SubjectAttendance) => subjectRisk(a) - subjectRisk(b) || (a.percent ?? 0) - (b.percent ?? 0)

/** Bunks Java allows right now: against the clear line when the college has one, else against the rule. */
export const bunksLeft = (s: SubjectAttendance) => (s.zone ? (s.zone === 'CLEAR' ? s.canSkipClear ?? 0 : 0) : s.canSkip)

/** What to do about a subject, in a few words. */
export function shortAdvice(s: SubjectAttendance): string {
  if (s.status === 'NO_CLASSES') return 'no classes yet'
  if (s.zone === 'CLEAR') return s.canSkipClear ? `can bunk ${s.canSkipClear}` : 'no bunks left'
  if (s.zone === 'CONDONATION') return s.clearReachable ? `attend ${s.mustAttendClear} to be clear` : "can't be clear this sem"
  if (s.status === 'DANGER') return s.reachable ? `attend next ${s.mustAttend}` : "can't recover this sem"
  return s.canSkip > 0 ? `can bunk ${s.canSkip}` : 'no bunks left'
}

/** One sentence that explains the advice, for an opened row. */
export function longAdvice(x: SubjectAttendance, s: AttendanceSummary): string {
  const rule = s.thresholdPercent
  const clear = s.clearPercent
  const n = (k: number) => `${k} bunk${k === 1 ? '' : 's'}`
  if (x.zone === 'CLEAR') return x.canSkip > (x.canSkipClear ?? 0) ? `${n(x.canSkip)} would still keep you at ${rule}% or more, but below ${clear}% you would have to apply for condonation.` : 'The requirement is met, no condonation needed.'
  if (x.zone === 'CONDONATION') return `Below ${clear}%: you can apply for condonation (through your proctor), and the HOD decides. ${x.canSkip === 0 ? 'No bunks left' : `${n(x.canSkip)} left`} before you drop below ${rule}%.`
  if (x.zone === 'NOT_ELIGIBLE') return `Below ${rule}% is not acceptable: not eligible in this course.${x.reachable ? ` Attend the next ${x.mustAttend} to reach ${rule}%.` : ''}${x.reachable && x.clearReachable ? ` ${x.mustAttendClear} in a row would make it clear.` : ''}`
  if (x.status === 'NO_CLASSES') return 'No classes counted yet.'
  if (x.status === 'DANGER') return x.reachable ? `Below the rule. Attend the next ${x.mustAttend} classes to be back at ${rule}%.` : `Even attending every class can't reach ${rule}% this sem. Talk to your faculty or HOD soon.`
  return x.canSkip > 0 ? `You can bunk ${x.canSkip} and still be at ${rule}% or more.` : `One more miss takes you below ${rule}%.`
}
