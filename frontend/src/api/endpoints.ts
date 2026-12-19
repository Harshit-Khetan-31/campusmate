import { API_URL, api, authHeader } from './client'
import type {
  AttendanceSummary, AuthResult, Brief, ChatReply, CheckinEntry, Deadline, Exam, Gpa, GpaTarget, ImportResult, PhotoRead,
  PendingCheckin, PlannerResult, RecentCheckin, Today, User, Week, WhatIfResult,
} from './types'

// One function per endpoint in contracts/API.md.
const json = (body: unknown) => JSON.stringify(body)

export const register = (name: string, email: string, password: string) =>
  api<AuthResult>('/auth/register', { method: 'POST', body: json({ name, email, password }) })
export const login = (email: string, password: string) =>
  api<AuthResult>('/auth/login', { method: 'POST', body: json({ email, password }) })
export const demoLogin = () => api<AuthResult>('/auth/demo', { method: 'POST' })
export const getMe = () => api<User>('/me')
export const setThreshold = (thresholdPercent: number) =>
  api<User>('/me/settings', { method: 'PATCH', body: json({ thresholdPercent }) })
export const loadSample = () => api<{ imported: Record<string, number> }>('/demo/sample', { method: 'POST' })
export const deleteMyData = () => api<{ deleted: boolean }>('/me/data', { method: 'DELETE' })
export function readPhoto(image: Blob, type: string) {
  const form = new FormData()
  form.append('image', image, 'photo.jpg')
  if (type !== 'auto') form.append('type', type)
  return api<PhotoRead>('/import/photo', { method: 'POST', body: form })
}

export const getSummary = () => api<AttendanceSummary>('/attendance/summary')
export const whatIf = (subjectCode: string, attendNext: number, missNext: number) =>
  api<WhatIfResult>('/attendance/what-if', { method: 'POST', body: json({ subjectCode, attendNext, missNext }) })
export const quickAdd = (subjects: { code?: string; name: string; attended: number; total: number }[]) =>
  api<AttendanceSummary>('/attendance/quick', { method: 'POST', body: json({ subjects }) })

export const getPending = () => api<PendingCheckin[]>('/checkin/pending')
export const checkin = (entries: CheckinEntry[]) =>
  api<{ saved: number; summary: AttendanceSummary }>('/checkin', { method: 'POST', body: json({ entries }) })
export const getRecentCheckins = () => api<RecentCheckin[]>('/checkin/recent')
export const undoCheckin = (id: number) => api<AttendanceSummary>(`/checkin/${id}`, { method: 'DELETE' })

export const planDaysOff = (from: string, to: string) =>
  api<PlannerResult>('/planner/days-off', { method: 'POST', body: json({ from, to }) })
export const getToday = () => api<Today>('/timetable/today')
export const getWeek = () => api<Week>('/timetable/week')
export const getDeadlines = (days = 0) => api<Deadline[]>(`/deadlines?days=${days}`)
export const setDeadlineDone = (id: number, done: boolean) =>
  api<Deadline>(`/deadlines/${id}`, { method: 'PATCH', body: json({ done }) })
export const getExams = () => api<Exam[]>('/exams/upcoming')
export const getGpa = () => api<Gpa>('/gpa')
export const gpaTarget = (targetCgpa: number, nextSemCredits: number) =>
  api<GpaTarget>('/gpa/target', { method: 'POST', body: json({ targetCgpa, nextSemCredits }) })

export const getBrief = () => api<Brief>('/mate/brief')
export const chat = (message: string) => api<ChatReply>('/chat', { method: 'POST', body: json({ message }) })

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
