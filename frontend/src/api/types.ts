// Types mirror contracts/API.md. Numbers here are computed by the Java backend; the UI never recalculates them.

export type Status = 'SAFE' | 'WARNING' | 'DANGER' | 'NO_CLASSES'
export type Mood = 'chill' | 'careful' | 'nudge' | 'motivate' | 'honest' | 'neutral'

export type User = { id: number; name: string; email: string; thresholdPercent: number; clearPercent: number | null; lastWorkingDay: string | null; hasData: boolean; demo: boolean }
export type Zone = 'CLEAR' | 'CONDONATION' | 'NOT_ELIGIBLE' | 'NO_CLASSES'
export type AuthResult = { token: string; user: User }
/** What the AI read from a photo: a draft in the CSV template's columns, checked by the student before import. */
export type PhotoRead = { type: string; columns: string[]; rows: Record<string, string>[]; notes: string }

export type SubjectAttendance = {
  subjectCode: string
  subjectName: string
  attended: number
  total: number
  percent: number | null
  status: Status
  canSkip: number
  mustAttend: number
  reachable: boolean
  /** The college's bands. Null unless the student set a clear percent. */
  zone: Zone | null
  canSkipClear: number | null
  mustAttendClear: number | null
  clearReachable: boolean
  /** Set for the parts (theory / lab) of an integrated course. */
  courseCode: string | null
  part: 'THEORY' | 'LAB' | null
}
export type IntegratedCourse = {
  courseCode: string
  courseName: string
  status: Status
  zone: Zone | null
  weakestPart: string
  parts: { subjectCode: string; subjectName: string; part: 'THEORY' | 'LAB'; percent: number | null; status: Status; zone: Zone | null }[]
}
export type AttendanceSummary = {
  asOf: string | null
  pendingCount: number
  thresholdPercent: number
  clearPercent: number | null
  overall: { attended: number; total: number; percent: number | null; status: Status }
  subjects: SubjectAttendance[]
  integrated: IntegratedCourse[]
}
export type WhatIfResult = { before: SubjectAttendance; after: SubjectAttendance }

export type CheckinStatus = 'WENT' | 'BUNKED' | 'CANCELLED'
export type CheckinEntry = { date: string; start: string | null; subjectCode: string; status: CheckinStatus }
export type PendingCheckin = { date: string; start: string; end: string; subjectCode: string; subjectName: string }
export type RecentCheckin = { id: number; date: string; start: string | null; subjectCode: string; status: CheckinStatus }

export type When = 'DONE' | 'NOW' | 'NEXT' | 'LATER'
export type ClassItem = {
  start: string
  end: string
  subjectCode: string
  subjectName: string
  room: string | null
  kind: 'LECTURE' | 'LAB' | 'TUTORIAL'
  nowOrNext: When
  /** Attendances this class counts as (some labs count as more than one). */
  countsAs: number
}
export type Today = { date: string; classes: ClassItem[]; lastWorkingDay: string | null }
export type Week = { days: Partial<Record<string, ClassItem[]>> }

export type PlannerResult = {
  from: string
  to: string
  fullDaysOff: string[]
  perSubject: { subjectCode: string; upcoming: number; skipBudget: number; remainingBudget: number }[]
  days: { date: string; classes: { start: string; subjectCode: string; decision: 'SKIP_OK' | 'ATTEND'; reason: string }[] }[]
  note: string
  /** What the plan kept every subject at (the rule, or the clear percent). */
  requiredPercent: number
}

export type Deadline = { id: number; title: string; subjectCode: string | null; due: string; daysLeft: number; done: boolean }
export type Exam = { id: number; subjectCode: string; name: string; date: string; start: string | null; room: string | null; daysLeft: number }
export type GpaSubject = { code: string; credits: number; grade: string; points: number }
/** A 0-credit course (PP / NP): shown on the card, never counted. */
export type GpaNonCredit = { code: string; grade: string }
/** sgpa and cgpaAfter are null for a semester that only has 0-credit courses. */
export type GpaSemester = {
  sem: number; sgpa: number | null; credits: number; cgpaAfter: number | null; subjects: GpaSubject[]; nonCredit: GpaNonCredit[]
}
export type Gpa = {
  semesters: GpaSemester[]
  cgpa: number | null
  totalCredits: number
  best: { sem: number; sgpa: number } | null
  latestChange: number | null
  settings: { totalSemesters: number; plannedCredits: number | null; lastSemester: number }
}
export type GpaTarget = { requiredSgpa: number; reachable: boolean }
export type DegreePlan = {
  status: 'SECURED' | 'REACHABLE' | 'NOT_REACHABLE'
  targetCgpa: number
  currentCgpa: number | null
  requiredSgpa: number
  maxCgpa: number
  minPassCgpa: number
  remainingCredits: number
  plannedCredits: number
  totalSemesters: number
  semesters: { sem: number; credits: number; requiredSgpa: number; projectedCgpa: number }[]
  nextSem: { sem: number; credits: number; requiredSgpa: number; reachable: boolean }
}

export type GradingScheme = {
  name: string
  cieMax: number
  seeRawMax: number
  seeScaledMax: number
  minCie: number
  minSeeRaw: number
  minTotal: number
  rounding: 'NONE' | 'UP' | 'HALF_UP' | 'DOWN'
  bands: { grade: string; minTotal: number; points: number }[]
  custom: boolean
}
export type SchemeCheck = {
  checked: number
  matched: number
  skipped: number
  custom: boolean
  mismatches: { semester: number; subjectCode: string; cie: number; seeRaw: number; recorded: string; computed: string | null; reason: string }[]
}
export type Marks = {
  semesters: { sem: number; subjects: { code: string; name: string | null; credits: number; cieObtained: number; cieMax: number; seeRaw: number | null; grade: string | null }[] }[]
  latestSemester: number | null
}
export type LadderStep = { grade: string; status: 'ALREADY_SAFE' | 'NEEDED' | 'NOT_REACHABLE'; seeNeeded: number }
export type PlannedSubject = {
  code: string; name: string | null; credits: number; cie: number; cieMax: number; grade: string | null; points: number
  status: 'DONE' | 'PASS_FAIL' | 'CANNOT_PASS' | 'ALREADY_SAFE' | 'NEEDED' | 'NOT_REACHABLE'
  seeNeeded: number; chosen: boolean; finalResult: boolean; passFailOnly: boolean; cannotPass: boolean; ladder: LadderStep[]
}
export type MarksPlan = {
  status: 'SECURED' | 'PLAN' | 'NOT_REACHABLE' | 'NOTHING_TO_PLAN'
  semester: number
  requiredSgpa: number | null
  plannedSgpa: number | null
  projectedCgpa: number | null
  maxSgpa: number | null
  maxCgpa: number | null
  credits: number
  seeMax: number
  totalSee: number
  avgSeePercent: number | null
  subjects: PlannedSubject[]
  schemeName: string
  schemeConfirmed: boolean
}

/** What a subject text in a timetable / attendance file turned into: an existing subject, or a new one made from it. */
export type SubjectNote = { label: string; code: string; name: string; isNew: boolean }
export type SubjectInfo = {
  code: string
  name: string
  credits: number
  part: 'THEORY' | 'LAB' | null
  componentOf: string | null
  hasAttendance: boolean
  inTimetable: boolean
}

export type ImportResult = {
  fileName: string
  type: string | null
  rowsRead: number
  valid: number
  imported: number
  preview: Record<string, string>[]
  errors: { row: number; field: string; message: string }[]
  subjects: SubjectNote[]
}

export type Figures = { attended: number; total: number }
export type StoredTotals = Figures & { asOf: string }
/** New totals the student typed in the chat. was = the figures they were shown. */
export type ChatTotals = Figures & { subjectCode: string; subjectName: string; adjust: boolean; asOf?: string | null; was: Figures | null }
export type LastDay = { date: string; was: string | null }
export type LabCount = { subjectCode: string; subjectName: string; countsAs: number; was: number }
export type ChatAction = { label: string; type: 'CHECKIN'; entry: CheckinEntry } | { label: string; type: 'TOTALS'; totals: ChatTotals }
  | { label: string; type: 'LAST_DAY'; lastDay: LastDay } | { label: string; type: 'LAB_COUNT'; labCount: LabCount }
export type ChatReply = {
  reply: string
  mode: 'ai' | 'rules'
  mood: Mood
  toolsUsed: string[]
  suggestions: string[]
  actions: ChatAction[]
  note: string | null
}
export type ChatTurn = { role: 'me' | 'mate'; text: string }
