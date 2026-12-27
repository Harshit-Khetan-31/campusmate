import type { SubjectAttendance } from '../api/types'
import { statusText, zoneRisk, zoneText } from './ui'

// Words and colours for one subject. Every number is Java's; nothing is worked out here.

export const subjectRisk = (s: SubjectAttendance) => (s.zone ? zoneRisk(s.zone) : s.status === 'DANGER' ? 0 : s.status === 'WARNING' ? 1 : s.status === 'SAFE' ? 2 : 3)
export const subjectTone = (s: SubjectAttendance) => (s.zone ? zoneText(s.zone) : statusText(s.status))

/** Most urgent first. */
export const byRisk = (a: SubjectAttendance, b: SubjectAttendance) => subjectRisk(a) - subjectRisk(b) || (a.percent ?? 0) - (b.percent ?? 0)

/** What to do about a subject, in a few words. */
export function shortAdvice(s: SubjectAttendance): string {
  if (s.status === 'NO_CLASSES') return 'no classes yet'
  if (s.zone === 'CLEAR') return s.canSkipClear ? `can bunk ${s.canSkipClear}` : 'no bunks left'
  if (s.zone === 'CONDONATION') return s.clearReachable ? `attend ${s.mustAttendClear} to be clear` : "can't be clear this sem"
  if (s.status === 'DANGER') return s.reachable ? `attend next ${s.mustAttend}` : "can't recover this sem"
  return s.canSkip > 0 ? `can bunk ${s.canSkip}` : 'no bunks left'
}
