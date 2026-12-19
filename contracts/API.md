# CampusMate API (v1)
Base: `/api`. JSON. Auth: `Authorization: Bearer <jwt>` on everything except `/api/health`, `/api/auth/*`.
Envelope: `{ "success": bool, "data": T|null, "error": { "code", "message", "fields" }|null }`.
Status labels: `SAFE | WARNING | DANGER | NO_CLASSES`. Threshold `p` default 75 (user setting).
Dates `YYYY-MM-DD`, times `HH:mm`. All numbers are computed in Java from the signed-in user's own data.

## Auth and account
| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /health | – | `{status:"UP"}` |
| POST | /auth/register | `{name,email,password}` (password ≥ 8) | `{token,user}` |
| POST | /auth/login | `{email,password}` | `{token,user}` |
| POST | /auth/demo | – | `{token,user}`: a fresh private demo account already loaded with sample data (one click, no sign-up) |
| GET | /me | – | `User` = `{id,name,email,thresholdPercent,hasData,demo}` |
| PATCH | /me/settings | `{thresholdPercent}` (50–100) | `User` |
| DELETE | /me/data | – | `{deleted:true}`: removes all of your imported data and check-ins; the account and settings stay |

## Your data (import)
| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /import/templates/{type} | type = subjects, timetable, attendance-daily, attendance-summary, deadlines, exams, grades, holidays | CSV file |
| POST | /import/preview | multipart `file`, `type` | `ImportResult` (nothing saved) |
| POST | /import/commit | multipart `file`, `type`, `mode` = replace/append | `ImportResult` (422 IMPORT_INVALID if any row is invalid; nothing saved) |
| POST | /import/auto | multipart `files` (1..10), `mode` = preview/commit, `replace` = true/false | `[ImportResult]`: type detected from headers (or sheet name for .xlsx); on commit, every valid file is saved in one transaction and files with errors are skipped |
| POST | /attendance/quick | `{subjects:[{code?, name, attended, total}]}` (1..20) | `AttendanceSummary` (creates/updates subjects + baseline as of today) |
| POST | /demo/sample | – | `{imported:{type:count}}`: replaces your data with the sample data. **Guest (demo) accounts only**; real accounts get 403 FORBIDDEN |
| POST | /import/photo | multipart `image` (JPG/PNG/WebP, up to 5 MB), `type` optional (subjects, timetable, attendance-summary, deadlines, exams, holidays, grades) | `PhotoRead` (nothing saved). 503 AI_UNAVAILABLE when no AI key is set or the AI call fails |

`ImportResult` = `{fileName, type|null, rowsRead, valid, imported, preview:[row maps, first 20], errors:[{row,field,message}]}`.

`PhotoRead` = `{type, columns:[string], rows:[{column:value}], notes}`: what the AI read from the photo, in the same columns as
that type's CSV template. It is a draft: the student checks and edits it, then the app sends it as a CSV file through
`/import/auto` (preview, then commit), so every row passes the same validation as an uploaded file. The AI never saves
anything and never computes attendance numbers. Example: `contracts/examples/import-photo.json`.

## Attendance and check-ins
| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /attendance/summary | – | `AttendanceSummary` |
| POST | /attendance/what-if | `{subjectCode, attendNext, missNext}` | `{before:SubjectAttendance, after:SubjectAttendance}` |
| GET | /checkin/pending | – | `[{date,start,end,subjectCode,subjectName}]`: past classes after your baseline with no mark yet (last 14 days) |
| POST | /checkin | `{entries:[{date,start,subjectCode,status}]}` status = WENT/BUNKED/CANCELLED | `{saved, summary:AttendanceSummary}` (marking the same class again changes the mark) |
| GET | /checkin/recent | – | `[{id,date,start,subjectCode,status}]` (last 20) |
| DELETE | /checkin/{id} | – | `AttendanceSummary` (undo) |

`AttendanceSummary` = `{asOf, pendingCount, thresholdPercent, overall:{attended,total,percent,status}, subjects:[SubjectAttendance]}`.
`SubjectAttendance` = `{subjectCode, subjectName, attended, total, percent, status, canSkip, mustAttend, reachable}`.
Live numbers = imported baseline (`attendance-summary`) + daily records / check-ins dated after the baseline's `as_of`.
WENT counts present, BUNKED absent, CANCELLED not counted; leave (`L`) counts absent (default college rule).

## Planner, timetable, work, GPA
| Method | Path | Body / query | Returns |
|---|---|---|---|
| POST | /planner/days-off | `{from, to}` (≤ 120 days) | `PlannerResult` |
| GET | /timetable/today | – | `{date, classes:[{start,end,subjectCode,subjectName,room,kind,nowOrNext}]}`, `nowOrNext` = NOW/NEXT/DONE/LATER |
| GET | /timetable/week | – | `{days:{MONDAY:[...],...}}` |
| GET | /deadlines | `days` (default 14, 0 = all) | `[{id,title,subjectCode,due,daysLeft,done}]` |
| PATCH | /deadlines/{id} | `{done}` | deadline |
| GET | /exams/upcoming | – | `[{id,subjectCode,name,date,start,room,daysLeft}]` |
| GET | /gpa | – | `{semesters:[{sem,sgpa,credits}], cgpa, totalCredits}`. Grades: O, A+, A, B+, B, C, P, F; PP/NP are valid only with 0 credits and never count (a semester with only PP/NP rows has no SGPA) |
| POST | /gpa/target | `{targetCgpa, nextSemCredits}` | `{requiredSgpa, reachable}` |

`PlannerResult`: `{from,to, fullDaysOff:[date], perSubject:[{subjectCode, upcoming, skipBudget, remainingBudget}],
 days:[{date, classes:[{start,subjectCode,decision:"SKIP_OK"|"ATTEND",reason}]}], note}`.

## Mate (chat)
| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /mate/brief | – | `{greeting, verdict, mood, chips:[string]}` (rules, instant) |
| POST | /chat | `{message}` (≤ 500 chars) | `{reply, mode:"ai"|"rules", mood, toolsUsed:[...], suggestions:[string], actions:[Action]}` |

`mood` = `chill | careful | nudge | motivate | honest | neutral` (from Java's status, never from the AI).
`Action` = `{label, type:"CHECKIN", entry:{date,start,subjectCode,status}}`: a confirm button. The **frontend** calls
`POST /checkin` with `entry` only when the student taps it; the AI never writes data.

## Chat tools (the only things the AI may call)
`attendance_summary()`, `safe_to_skip(subjectCode)`, `what_if(subjectCode, attendNext, missNext)`,
`days_off(from,to)`, `today_classes()`, `week_timetable()`, `deadlines(days)`, `upcoming_exams()`, `gpa()`,
`gpa_target(targetCgpa,nextSemCredits)`, `pending_checkins()`.
All run as the signed-in user. No tool takes a user id. No tool writes data.

## Error codes
VALIDATION_FAILED 400 · UNAUTHENTICATED 401 · FORBIDDEN 403 · NOT_FOUND 404 · NO_DATA 409 · FILE_TOO_LARGE 413 ·
UNSUPPORTED_FILE 415 · IMPORT_INVALID 422 · AI_UNAVAILABLE 503 (chat falls back to rules instead of returning this) ·
INTERNAL_ERROR 500 · EMAIL_TAKEN 409 (register) · RATE_LIMITED 429 (auth: too many demo/login/register tries from one IP; wait and retry)
