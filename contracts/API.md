# CampusMate API (v1)
Base: `/api`. JSON. Auth: `Authorization: Bearer <jwt>` on everything except `/api/health`, `/api/auth/register`, `/api/auth/login` and `/api/auth/demo`.
A login that was cancelled, expired or belongs to a deleted account gets 401 UNAUTHENTICATED.
Envelope: `{ "success": bool, "data": T|null, "error": { "code", "message", "fields" }|null }`.
Status labels: `SAFE | WARNING | DANGER | NO_CLASSES`. Threshold `p` default 75 (user setting).
Dates `YYYY-MM-DD`, times `HH:mm`. All numbers are computed in Java from the signed-in user's own data.

## Auth and account
| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /health | – | `{status:"UP"}` |
| POST | /auth/register | `{name,email,password,remember?}` (password ≥ 8; `remember` as in login) | `{token,user}` |
| POST | /auth/login | `{email,password,remember?}` | `{token,user}`. `remember` true = keep me signed in on this device: valid 30 days, renewable up to 180 days after the password was typed. false (default) = 24 h, not renewable. Example: `contracts/examples/auth-login.json` |
| POST | /auth/demo | – | `{token,user}`: a fresh private demo account already loaded with sample data (one click, no sign-up). Never kept |
| POST | /auth/renew | – (kept login) | `{token}`: the same login with a fresh 30 days. 403 FORBIDDEN for a login that is not kept |
| POST | /auth/logout-all | – (login) | `{signedOut:true}`: every token of this student stops working, this one too |
| GET | /me | – | `User` = `{id,name,email,thresholdPercent,clearPercent|null,lastWorkingDay|null,hasData,demo}` |
| PATCH | /me/settings | `{thresholdPercent (50–100), clearPercent (51–100, above the rule) or null/omitted for none}` | `User`. `clearPercent` = the college's minimum requirement (e.g. 85): at least it is clear, from the rule up to it the student can apply for the HOD's condonation, below the rule is not eligible |
| PATCH | /subjects/{code}/component | `{componentOf: code|null, part: THEORY|LAB}` | `AttendanceSummary`. Links a subject as the theory/lab part of another (integrated course); null unlinks. 400 for itself, nesting or a bad part; 404 for an unknown subject |
| PUT | /me/last-working-day | `{date|null}` (at most a year from today) | `User`. After this day no classes are counted, asked about or planned; null = not known. A new timetable or deleting the data clears a day that is over |
| DELETE | /me/data | – | `{deleted:true}`: removes all of your imported data and check-ins; the account and settings stay |
| POST | /me/delete | `{password}` | `{deleted:true}`: removes your account and everything in it, for good; every login of it stops working and the email can sign up again. A wrong password is **400** VALIDATION_FAILED (not 401: the login itself is still good) and deletes nothing. Guests get 403 (guest accounts are removed after 24 h). At most 10 tries per account in 15 minutes, then 429 RATE_LIMITED |

## Your data (import)
| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /import/templates/{type} | type = subjects, timetable, attendance-daily, attendance-summary, deadlines, exams, grades, marks, holidays | CSV file |
| POST | /import/preview | multipart `file`, `type` | `ImportResult` (nothing saved) |
| POST | /import/commit | multipart `file`, `type`, `mode` = replace/append | `ImportResult` (422 IMPORT_INVALID if any row is invalid; nothing saved) |
| POST | /import/auto | multipart `files` (1..10), `mode` = preview/commit, `replace` = true/false (for `grades` and `marks`, replace swaps only the semesters that are in the file; other semesters stay) | `[ImportResult]`: type detected from headers (or sheet name for .xlsx); on commit, every valid file is saved in one transaction and files with errors are skipped |
| GET | /subjects | – | `[SubjectInfo]` = `{code, name, credits, part|null, componentOf|null, hasAttendance, inTimetable}`: every subject you have, wherever it came from. The attendance form uses the ones with `hasAttendance:false` |
| PATCH | /subjects/{code} | `{name (1..120), credits? (0..40)}` | `[SubjectInfo]` (rename: timetable photos give short names) |
| PATCH | /subjects/{code}/lab | `{countsAs}` (1..4) | `AttendanceSummary`. How many attendances one lab session of this subject counts as (normally 1). Lab periods straight after each other are one session |
| POST | /attendance/quick | `{subjects:[{code?, name, attended, total}]}` (1..20) | `AttendanceSummary` (creates/updates subjects + baseline as of today) |
| POST | /attendance/totals | `{subjectCode, attended, total, adjust?, asOf?, was?:{attended,total}}` | `{summary, previous:{attended,total,asOf}|null, saved:{attended,total}}`. Sets one existing subject's totals. Normally they count up to today, or up to `asOf` (never later than today): earlier unmarked classes are taken as included, later ones are added on top. `saved` = the subject's live figures afterwards. `adjust:true` = classes were added to the current figures: the "as of" date and unmarked classes stay. `was` = the figures the student saw; if they changed meanwhile, 400 and nothing is saved |
| POST | /attendance/totals/undo | `{subjectCode, saved:{attended,total}, previous:{attended,total,asOf}|null}` | `AttendanceSummary`. Puts `previous` back (null = there were no totals). 400 if the subject's figures are no longer `saved` |
| POST | /demo/sample | – | `{imported:{type:count}}`: replaces your data with the sample data. **Guest (demo) accounts only**; real accounts get 403 FORBIDDEN |
| POST | /import/photo | multipart `image` (JPG/PNG/WebP, up to 5 MB), `type` optional (subjects, timetable, attendance-summary, deadlines, exams, holidays, grades, marks) | `PhotoRead` (nothing saved). 503 AI_UNAVAILABLE when no AI key is set or the AI call fails |

`ImportResult` = `{fileName, type|null, rowsRead, valid, imported, preview:[row maps, first 20], errors:[{row,field,message}], subjects:[{label,code,name,isNew}]}`.
`subjects` (timetable, attendance-summary and attendance-daily files only): what each `subject_code` text turned into when it was not simply an existing code. The text may be a code, a name, initials ("OS") or the start of a name ("CHE"): it is matched to your subject when exactly one fits, otherwise a NEW subject is made from it (name = the text, code made from it) and created when the file is saved. A preview saves nothing. Files can therefore come in any order.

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

`AttendanceSummary` = `{asOf, pendingCount, thresholdPercent, clearPercent|null, overall:{attended,total,percent,status}, subjects:[SubjectAttendance], integrated:[IntegratedCourse]}`.
`SubjectAttendance` = `{subjectCode, subjectName, attended, total, percent, status, canSkip, mustAttend, reachable, zone|null, canSkipClear|null, mustAttendClear|null, clearReachable, courseCode|null, part|null}`.
`status`/`canSkip`/`mustAttend` are against the rule (e.g. 75%). With a `clearPercent`: `zone` = CLEAR (at least clearPercent) / CONDONATION (at least the rule but below clearPercent) / NOT_ELIGIBLE (below the rule) / NO_CLASSES; `canSkipClear` = classes that can be missed and still be at clearPercent or more; `mustAttendClear` = classes in a row to get to clearPercent. `courseCode`/`part` (THEORY|LAB) are set on the parts of an integrated course.
`IntegratedCourse` = `{courseCode, courseName, status, zone|null, weakestPart, parts:[{subjectCode, subjectName, part, percent, status, zone}]}`: each part must meet the rule on its own, so the course is as good as its weakest part.
Live numbers = imported baseline (`attendance-summary`) + daily records / check-ins dated after the baseline's `as_of`.
WENT counts present, BUNKED absent, CANCELLED not counted; leave (`L`) counts absent (default college rule).

## Planner, timetable, work, GPA
| Method | Path | Body / query | Returns |
|---|---|---|---|
| POST | /planner/days-off | `{from, to, stayClear?}` (≤ 120 days). With a `clearPercent`: `stayClear` omitted/true plans to stay at it or more, false plans against the rule only | `PlannerResult` |
| GET | /timetable/today | – | `{date, classes:[{start,end,subjectCode,subjectName,room,kind,nowOrNext,countsAs}]}`, `nowOrNext` = NOW/NEXT/DONE/LATER; lab periods straight after each other are one class, `countsAs` = attendances it counts as; empty after the last working day. Also `lastWorkingDay` (or null) |
| GET | /timetable/week | – | `{days:{MONDAY:[...],...}}` |
| GET | /deadlines | `days` (default 14, 0 = all) | `[{id,title,subjectCode,due,daysLeft,done}]` |
| PATCH | /deadlines/{id} | `{done}` | deadline |
| GET | /exams/upcoming | – | `[{id,subjectCode,name,date,start,room,daysLeft}]` |
| GET | /gpa | – | `GpaOverview` (below). Grades: O, A+, A, B+, B, C, P, F; PP/NP are valid only with 0 credits and never count (a semester with only PP/NP rows has no SGPA) |
| POST | /gpa/target | `{targetCgpa, nextSemCredits}` | `{requiredSgpa, reachable}`: SGPA needed in one next semester (rounded up so it is enough) |
| POST | /gpa/target-plan | `{targetCgpa}` | `DegreePlan`: the rest of the degree, from your saved settings below |
| PUT | /gpa/settings | `{totalSemesters (1..12), plannedCredits (1..60 or null = average of your semesters)}` | `{totalSemesters, plannedCredits, lastSemester}` |
| GET | /marks | – | `{semesters:[{sem, subjects:[{code,name|null,credits,cieObtained,cieMax,seeRaw|null,grade|null}]}], latestSemester}` (latest = newest semester with a subject still without a final grade) |
| POST | /gpa/marks-plan | `{semester?, targetCgpa? xor targetSgpa?, chosen?:{subjectCode:grade}}` | `MarksPlan`. 409 NO_DATA when there are no marks for that semester |
| POST | /gpa/marks-needed | `{semester?, subjectCode (code or name), grade}` | `MarksNeeded` |
| GET | /grading-scheme | – | `GradingScheme`: yours, or the typical 50 + 50 one with `custom:false` |
| PUT | /grading-scheme | `GradingScheme` | saved scheme (400 with the reasons if the bands are inconsistent) |
| DELETE | /grading-scheme | – | back to the typical scheme |
| GET | /grading-scheme/check | – | `SchemeCheck`: replays your past subjects (those with `seeRaw` and `grade`) through the scheme |

`GpaOverview` = `{semesters:[{sem, sgpa|null, credits, cgpaAfter|null, subjects:[{code,credits,grade,points}], nonCredit:[{code,grade}]}], cgpa|null, totalCredits, best:{sem,sgpa}|null, latestChange|null, settings:{totalSemesters,plannedCredits|null,lastSemester}}`.
`sgpa`/`cgpaAfter` are null for a semester that has only 0-credit courses. `nonCredit` are 0-credit courses (PP/NP): shown, never counted.
`DegreePlan` = `{status: SECURED|REACHABLE|NOT_REACHABLE, targetCgpa, currentCgpa, requiredSgpa (rounded up), maxCgpa (all O), minPassCgpa (lowest passing grade), remainingCredits, plannedCredits, totalSemesters, semesters:[{sem,credits,requiredSgpa,projectedCgpa}], nextSem:{sem,credits,requiredSgpa,reachable}}`.
`GradingScheme` = `{name, cieMax, seeRawMax, seeScaledMax, minCie, minSeeRaw, minTotal, rounding: NONE|UP|HALF_UP|DOWN, bands:[{grade,minTotal,points}], custom}`.
Total = CIE + scaled exam marks. F is implicit when a pass minimum is missed or no band is reached. Band points must match the 10-point table.
`MarksPlan` = `{status: SECURED|PLAN|NOT_REACHABLE|NOTHING_TO_PLAN, semester, requiredSgpa, plannedSgpa, projectedCgpa, maxSgpa, maxCgpa, credits, seeMax, totalSee, avgSeePercent, subjects:[{code,name,credits,cie,cieMax,grade,points,status: DONE|PASS_FAIL|CANNOT_PASS|ALREADY_SAFE|NEEDED|NOT_REACHABLE, seeNeeded, chosen, finalResult, passFailOnly, cannotPass, ladder:[{grade,status,seeNeeded}]}], schemeName, schemeConfirmed}`.
The plan reaches the target with the fewest exam marks in total and every subject passing. All of it is an estimate from the grading scheme; `schemeConfirmed:false` means the student has not saved their own yet.
`MarksNeeded` = `{subjectCode, subjectName|null, semester, grade, status: ALREADY_SAFE|NEEDED|NOT_REACHABLE, seeNeeded, seeMax, cie, cieMax, ladder, schemeConfirmed}`.
`SchemeCheck` = `{checked, matched, skipped, custom, mismatches:[{semester,subjectCode,cie,seeRaw,recorded,computed|null,reason}]}`.

`PlannerResult`: `{from,to, fullDaysOff:[date], perSubject:[{subjectCode, upcoming, skipBudget, remainingBudget}],
 days:[{date, classes:[{start,subjectCode,decision:"SKIP_OK"|"ATTEND",reason}]}], note, requiredPercent}`. `requiredPercent` says what every subject was kept at (the rule, or the clear percent).

## Mate (chat)
| Method | Path | Body / query | Returns |
|---|---|---|---|
| GET | /mate/brief | – | `{greeting, verdict, mood, chips:[string]}` (rules, instant) |
| POST | /chat | `{message, history?:[{role:"me"|"mate", text}]}` (message ≤ 500 chars; history: the last 8 messages at most, ≤ 1000 chars each) | `{reply, mode:"ai"|"rules", mood, toolsUsed:[...], suggestions:[string], actions:[Action], note: string|null}` |

`history` only gives context ("aur dbms?"). It is never proof for a number. `mode:"rules"` = basic mode (no AI key, AI down, or the daily
limit per student is reached). `note` = a small line under the answer, e.g. classes not marked yet; small talk never has one.
Mate answers in the language of the student's message (English, Hinglish, or Hindi script; a message like "dbms?" follows the chat so far, and "reply in English" wins), as short as the question allows, and only gives data when asked.
`mood` = `chill | careful | nudge | motivate | honest | neutral` (from Java's status, never from the AI).
`Action` = `{label, type:"CHECKIN", entry:{date,start,subjectCode,status}}`: a confirm button. The **frontend** calls
`POST /checkin` with `entry` only when the student taps it; the AI never writes data. The second kind is
`{label, type:"TOTALS", totals:{subjectCode, subjectName, attended, total, adjust, was:{attended,total}|null}}` (new totals the student typed): on a tap
the frontend calls `POST /attendance/totals`, then offers Undo (`contracts/examples/chat-totals.json`). `totals.asOf` may be set (figures up to that day). Two more kinds:
`{label, type:"LAST_DAY", lastDay:{date, was|null}}` → `PUT /me/last-working-day`, and
`{label, type:"LAB_COUNT", labCount:{subjectCode, subjectName, countsAs, was}}` → `PATCH /subjects/{code}/lab`. Undo sends `was` back (`contracts/examples/chat-last-day.json`, `chat-lab-count.json`).

## Chat tools (the only things the AI may call)
`attendance_summary()`, `safe_to_skip(subjectCode)`, `what_if(subjectCode, attendNext, missNext)`,
`days_off(from,to)`, `today_classes()`, `week_timetable()`, `deadlines(days)`, `upcoming_exams()`, `gpa()`,
`cgpa_goal(targetCgpa)` (from results alone: the average SGPA for the rest of the degree; with internal marks for the running semester: exam marks per subject),
`gpa_target(targetCgpa,nextSemCredits)`, `marks_needed(subjectCode,grade)`, `marks_plan(targetCgpa|targetSgpa)`, `pending_checkins()`,
`timetable_day(date)`, `attendance_history(subjectCode?)`, `holidays()`, `my_rules()`, `offer_checkin(subjectCode, status)` (only prepares the
confirm button for today's class; nothing is saved until the student taps it),
`count_classes(from, to, subjectCode?)` (classes in the timetable between two dates, without holidays, cancelled classes and days after the last working day),
`semester_outlook(subjectCode?, until?)` (classes left, best possible percent, how many must be attended and can be missed),
`offer_last_working_day(date)` and `offer_lab_count(subjectCode, countsAs)` (only prepare a Save button),
`offer_totals(updates:[{subjectCode, attended?, total?, addAttended?, addTotal?, percent?, until?}])` (only prepares Update buttons for new attendance totals.
Java takes a number only if the student typed it, works out old and new figures, and turns a percentage into class counts by counting the timetable up to `until`; it asks when that is not possible).
All run as the signed-in user. No tool takes a user id. No tool writes data.

## Error codes
VALIDATION_FAILED 400 · UNAUTHENTICATED 401 · FORBIDDEN 403 · NOT_FOUND 404 · NO_DATA 409 · FILE_TOO_LARGE 413 ·
UNSUPPORTED_FILE 415 · IMPORT_INVALID 422 · AI_UNAVAILABLE 503 (chat falls back to rules instead of returning this) ·
INTERNAL_ERROR 500 · EMAIL_TAKEN 409 (register) · RATE_LIMITED 429 (auth: too many demo/login/register tries from one IP; wait and retry)
