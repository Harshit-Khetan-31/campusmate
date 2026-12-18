# CampusMate API (v1)
Base: `/api`. JSON. Auth: `Authorization: Bearer <jwt>` on everything except `/api/health`, `/api/auth/*`.
Envelope: `{ "success": bool, "data": T|null, "error": { "code", "message", "fields" }|null }`.
Status labels: `SAFE | WARNING | DANGER | NO_CLASSES`. Threshold `p` default 75 (user setting).

| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /health | – | `{status:"UP"}` |
| POST | /auth/register | `{name,email,password}` | `{token,user}` |
| POST | /auth/login | `{email,password}` | `{token,user}` |
| GET | /me | – | `{id,name,email,thresholdPercent,hasData}` |
| PATCH | /me/settings | `{thresholdPercent}` (50–100) | user |
| GET | /import/templates/{type} | type = subjects, timetable, attendance-daily, attendance-summary, deadlines, exams, grades, holidays | CSV file |
| POST | /import/preview | multipart `file`, `type` | `{rowsRead, valid:[...first 20], errors:[{row,field,message}]}` |
| POST | /import/commit | multipart `file`, `type`, `mode` = replace/append | `{imported, skipped, errors}` |
| GET | /attendance/summary | – | `{overall, subjects:[SubjectAttendance]}` |
| POST | /attendance/what-if | `{subjectCode, attendNext, missNext}` | `{before, after}` |
| POST | /planner/days-off | `{from, to}` (ISO dates) | `PlannerResult` |
| GET | /timetable/today | – | `{date, classes:[{start,end,subjectCode,subjectName,room,nowOrNext}]}` |
| GET | /timetable/week | – | `{days:{MONDAY:[...],...}}` |
| GET | /deadlines | `days` (default 14) | `[{id,title,subjectCode,due,daysLeft,done}]` |
| PATCH | /deadlines/{id} | `{done}` | deadline |
| GET | /exams/upcoming | – | `[{subjectCode,name,date,start,room,daysLeft}]` |
| GET | /gpa | – | `{semesters:[{sem,sgpa,credits}], cgpa}` |
| POST | /gpa/target | `{targetCgpa, nextSemCredits}` | `{requiredSgpa, reachable}` |
| POST | /chat | `{message}` | `{reply, mode:"ai"|"rules", toolsUsed:[...], data?}` |

`SubjectAttendance`: `{subjectCode, subjectName, attended, total, percent, status, canSkip, mustAttend, reachable}`.
`PlannerResult`: `{from,to, fullDaysOff:[date], perSubject:[{subjectCode, upcoming, skipBudget, remainingBudget}],
 days:[{date, classes:[{start,subjectCode,decision:"SKIP_OK"|"ATTEND",reason}]}], note}`.

## Chat tools (the only things the AI may call)
`attendance_summary()`, `safe_to_skip(subjectCode)`, `what_if(subjectCode, attendNext, missNext)`,
`days_off(from,to)`, `today_classes()`, `week_timetable()`, `deadlines(days)`, `upcoming_exams()`, `gpa()`, `gpa_target(targetCgpa,nextSemCredits)`.
All run as the signed-in user. No tool takes a user id.

## Error codes
VALIDATION_FAILED 400 · UNAUTHENTICATED 401 · FORBIDDEN 403 · NOT_FOUND 404 · FILE_TOO_LARGE 413 · UNSUPPORTED_FILE 415 ·
IMPORT_INVALID 422 · NO_DATA 409 · AI_UNAVAILABLE 503 (chat falls back to rules instead of returning this) · INTERNAL_ERROR 500
