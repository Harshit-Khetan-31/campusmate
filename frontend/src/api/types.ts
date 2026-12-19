// Types mirror contracts/API.md. Numbers here are computed by the Java backend; the UI never recalculates them.

export type Status = 'SAFE' | 'WARNING' | 'DANGER' | 'NO_CLASSES'
export type Mood = 'chill' | 'careful' | 'nudge' | 'motivate' | 'honest' | 'neutral'

export type User = { id: number; name: string; email: string; thresholdPercent: number; hasData: boolean; demo: boolean }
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
}
export type AttendanceSummary = {
  asOf: string | null
  pendingCount: number
  thresholdPercent: number
  overall: { attended: number; total: number; percent: number | null; status: Status }
  subjects: SubjectAttendance[]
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
}
export type Today = { date: string; classes: ClassItem[] }
export type Week = { days: Partial<Record<string, ClassItem[]>> }

export type PlannerResult = {
  from: string
  to: string
  fullDaysOff: string[]
  perSubject: { subjectCode: string; upcoming: number; skipBudget: number; remainingBudget: number }[]
  days: { date: string; classes: { start: string; subjectCode: string; decision: 'SKIP_OK' | 'ATTEND'; reason: string }[] }[]
  note: string
}

export type Deadline = { id: number; title: string; subjectCode: string | null; due: string; daysLeft: number; done: boolean }
export type Exam = { id: number; subjectCode: string; name: string; date: string; start: string | null; room: string | null; daysLeft: number }
export type Gpa = { semesters: { sem: number; sgpa: number; credits: number }[]; cgpa: number | null; totalCredits: number }
export type GpaTarget = { requiredSgpa: number; reachable: boolean }

export type ImportResult = {
  fileName: string
  type: string | null
  rowsRead: number
  valid: number
  imported: number
  preview: Record<string, string>[]
  errors: { row: number; field: string; message: string }[]
}

export type ChatAction = { label: string; type: 'CHECKIN'; entry: CheckinEntry }
export type ChatReply = {
  reply: string
  mode: 'ai' | 'rules'
  mood: Mood
  toolsUsed: string[]
  suggestions: string[]
  actions: ChatAction[]
}
export type Brief = { greeting: string; verdict: string; mood: Mood; chips: string[] }
