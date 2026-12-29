import { API_URL, api, authHeader } from './client'
import { getToken, renewalDue, replaceToken } from '../auth/session'
import type {
  AttendanceSummary, AuthResult, ChatReply, ChatTotals, ChatTurn, CheckinEntry, Figures, StoredTotals, Deadline, DegreePlan, Exam, Gpa, GpaTarget, GradingScheme,
  ImportResult, Marks, MarksPlan, SubjectInfo, PhotoRead, PendingCheckin, PlannerResult, RecentCheckin, SchemeCheck, Today, User, Week,
  WhatIfResult,
} from './types'

// One function per endpoint in contracts/API.md.
const json = (body: unknown) => JSON.stringify(body)

export const register = (name: string, email: string, password: string, remember: boolean) =>
  api<AuthResult>('/auth/register', { method: 'POST', body: json({ name, email, password, remember }) })
export const login = (email: string, password: string, remember: boolean) =>
  api<AuthResult>('/auth/login', { method: 'POST', body: json({ email, password, remember }) })
export const demoLogin = () => api<AuthResult>('/auth/demo', { method: 'POST' })
export const logoutAll = () => api<{ signedOut: boolean }>('/auth/logout-all', { method: 'POST' })
/** If this fails (server asleep, no internet) the old token simply stays; the next visit tries again. */
export async function renewLogin() {
  const old = getToken()
  if (!old || !renewalDue()) return
  try {
    replaceToken(old, (await api<{ token: string }>('/auth/renew', { method: 'POST' })).token)
  } catch { /* a refused token is already handled in api() */ }
}
export const getMe = () => api<User>('/me')
export const setThreshold = (thresholdPercent: number, clearPercent: number | null) =>
  api<User>('/me/settings', { method: 'PATCH', body: json({ thresholdPercent, clearPercent }) })
export const setComponent = (code: string, componentOf: string | null, part: 'THEORY' | 'LAB' | null) =>
  api<AttendanceSummary>(`/subjects/${encodeURIComponent(code)}/component`, { method: 'PATCH', body: json({ componentOf, part }) })
export const loadSample = () => api<{ imported: Record<string, number> }>('/demo/sample', { method: 'POST' })
export const deleteMyData = () => api<{ deleted: boolean }>('/me/data', { method: 'DELETE' })
export function readPhoto(image: Blob, type: string) {
  const form = new FormData()
  form.append('image', image, 'photo.jpg')
  if (type !== 'auto') form.append('type', type)
  return api<PhotoRead>('/import/photo', { method: 'POST', body: form })
}

export const getSubjects = () => api<SubjectInfo[]>('/subjects')
export const renameSubject = (code: string, name: string) =>
  api<SubjectInfo[]>(`/subjects/${encodeURIComponent(code)}`, { method: 'PATCH', body: json({ name }) })

export const getSummary = () => api<AttendanceSummary>('/attendance/summary')
export const whatIf = (subjectCode: string, attendNext: number, missNext: number) =>
  api<WhatIfResult>('/attendance/what-if', { method: 'POST', body: json({ subjectCode, attendNext, missNext }) })
export const quickAdd = (subjects: { code?: string; name: string; attended: number; total: number }[]) =>
  api<AttendanceSummary>('/attendance/quick', { method: 'POST', body: json({ subjects }) })

export const getPending = () => api<PendingCheckin[]>('/checkin/pending')
export const checkin = (entries: CheckinEntry[]) =>
  api<{ saved: number; summary: AttendanceSummary }>('/checkin', { method: 'POST', body: json({ entries }) })
export const setTotals = ({ subjectCode, attended, total, adjust, asOf, was }: ChatTotals) =>
  api<{ summary: AttendanceSummary; previous: StoredTotals | null; saved: Figures }>('/attendance/totals', { method: 'POST', body: json({ subjectCode, attended, total, adjust, asOf, was }) })
export const setLastWorkingDay = (date: string | null) => api<User>('/me/last-working-day', { method: 'PUT', body: json({ date }) })
export const setLabCount = (code: string, countsAs: number) =>
  api<AttendanceSummary>(`/subjects/${encodeURIComponent(code)}/lab`, { method: 'PATCH', body: json({ countsAs }) })
export const undoTotals = (body: { subjectCode: string; saved: Figures; previous: StoredTotals | null }) =>
  api<AttendanceSummary>('/attendance/totals/undo', { method: 'POST', body: json(body) })
export const getRecentCheckins = () => api<RecentCheckin[]>('/checkin/recent')
export const undoCheckin = (id: number) => api<AttendanceSummary>(`/checkin/${id}`, { method: 'DELETE' })

export const planDaysOff = (from: string, to: string, stayClear?: boolean) =>
  api<PlannerResult>('/planner/days-off', { method: 'POST', body: json({ from, to, stayClear }) })
export const getToday = () => api<Today>('/timetable/today')
export const getWeek = () => api<Week>('/timetable/week')
export const getDeadlines = (days = 0) => api<Deadline[]>(`/deadlines?days=${days}`)
export const setDeadlineDone = (id: number, done: boolean) =>
  api<Deadline>(`/deadlines/${id}`, { method: 'PATCH', body: json({ done }) })
export const getExams = () => api<Exam[]>('/exams/upcoming')
export const getGpa = () => api<Gpa>('/gpa')
export const gpaTarget = (targetCgpa: number, nextSemCredits: number) =>
  api<GpaTarget>('/gpa/target', { method: 'POST', body: json({ targetCgpa, nextSemCredits }) })

export const degreePlan = (targetCgpa: number) =>
  api<DegreePlan>('/gpa/target-plan', { method: 'POST', body: json({ targetCgpa }) })
export const saveGpaSettings = (totalSemesters: number, plannedCredits: number | null) =>
  api<Gpa['settings']>('/gpa/settings', { method: 'PUT', body: json({ totalSemesters, plannedCredits }) })
export const getMarks = () => api<Marks>('/marks')
export const marksPlan = (body: { semester?: number; targetCgpa?: number; targetSgpa?: number; chosen?: Record<string, string> }) =>
  api<MarksPlan>('/gpa/marks-plan', { method: 'POST', body: json(body) })
export const getScheme = () => api<GradingScheme>('/grading-scheme')
export const saveScheme = (s: GradingScheme) => api<GradingScheme>('/grading-scheme', { method: 'PUT', body: json(s) })
export const resetScheme = () => api<GradingScheme>('/grading-scheme', { method: 'DELETE' })
export const checkScheme = () => api<SchemeCheck>('/grading-scheme/check')

export const chat = (body: { message: string; history: ChatTurn[] }) => api<ChatReply>('/chat', { method: 'POST', body: json(body) })

export function autoImport(files: File[], commit: boolean, replace: boolean) {
  const form = new FormData()
  files.forEach((f) => form.append('files', f))
  form.append('mode', commit ? 'commit' : 'preview')
  form.append('replace', String(replace))
  return api<ImportResult[]>('/import/auto', { method: 'POST', body: form })
}

export async function downloadTemplate(type: string) {
  const res = await fetch(`${API_URL}/import/templates/${type}`, { headers: authHeader() })
  if (!res.ok) throw new Error('Could not download the template.')
  const blob = await res.blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${type}-template.csv`
  a.click()
  URL.revokeObjectURL(url)
}
