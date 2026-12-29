# Progress
## Now (night of 2026-12-18 to 19)
- Look: chalkboard (docs/prototypes/chalkboard-homepage.html, docs/REFERENCES.md). No emojis, no blue/purple. Backend Java + Neon; Supabase not used. Hosting: Vercel (frontend) + Render (Docker backend) + Neon. Later ideas: docs/ROADMAP.md.
- **Verified against the real Neon database:** Flyway V1 migration, all 7 ApiFlowIT tests (user isolation, sample data numbers, drop-all-files import, bad rows saved nothing, check-in bunk + undo, Mate asks about unmarked classes first, one-click demo account), full `scripts/check.sh` passes (backend tests, frontend build, secret scan).
- **Seen running in a browser (headless Chrome):** homepage story (preloader, 80% board, classroom ending), Try with sample data, Today with check-in card, bunk updates numbers live (OS 27/40 -> 27/41), Attendance, Planner, Work, GPA, Chat load without console errors.
- Fixed tonight: RuleBasedChatEngine needed @Autowired on its public constructor; ChatPanel effect returned a value (React warning).
## Done 2026-12-19 (review + hardening, uncommitted)
- /review and security-reviewer run: no high findings. Fixed: per-IP rate limits on /auth/demo, /register, /login (new RATE_LIMITED 429 in contracts/API.md), guest accounts deleted after 24 h, whole-number chat number guard (evidence no longer includes the student's message), tool-argument clamps + per-tool error handling, xlsx zip-bomb limits / sheet and row caps / magic-byte checks / .txt removed, random guest password and no password login for guests, login timing equalised, 400/405 handlers, FRONTEND_ORIGIN validation, CSP headers in frontend/vercel.json, Locale.ROOT.
- Tests: all backend tests pass incl. 7 ApiFlowIT on Neon; frontend build ok. Committed b88915d.
- Docker image built locally and run with 512 MB limit against Neon: health UP, demo login works, ~285 MB RAM, 6th demo call in an hour gets 429.
- Hosting decided: Vercel (frontend) + Render (backend, Docker) + Neon. Free tier for the demo; Render Starter + own domain later for real users.
## Done 2026-12-19 night (live: Vercel campusmate-app-silk + Render campusmate-01na)
- Photo import: POST /import/photo (Groq vision, draft rows only) -> editable table -> normal /import/auto validation. Needs GROQ_API_KEY on Render.
- Real accounts can't load sample data (403); DELETE /me/data with typed confirm; Welcome/Data pages hide sample for real users.
- Cold-start: client retries up to 90 s with a "Waking up the server" banner; homepage and login ping /health early.
- Mobile homepage: 80% digits no longer overlap, maths lines fit; logo on homepage goes to login (or app if signed in); smoother Lenis.
- Also: realistic classroom ending, interactive login (Mate covers eyes on password), mobile padding under Ask Mate.
- Hostel Wi-Fi: site now calls same-origin /api (Vercel rewrite -> Render), fonts bundled, per-IP limits raised (verified: browser only contacts the vercel.app host; login, demo, multipart import work through the proxy).
- Render is now running the new backend (/import/photo and DELETE /me/data answer 401 live). Still needed: GROQ_API_KEY on Render for photo reading.
- Hostel network checked from the student's laptop (public IP 123.63.87.133): Vercel, Render, GitHub, Groq, fonts all reachable; the only failure was Render's cold start (first requests 25 s+). Slow-request banner added (532b023). Keep-warm: student to add UptimeRobot on /api/health, or approve a GitHub Actions cron (file left uncommitted in .github/).
- Local secrets/.env still has the OLD Neon password (ApiFlowIT can't connect locally); Render has the new one.
- Speed (8440166, 9f4492e): summary reuses loaded rows (5 fewer queries), Today staggers requests, Hikari warm pool, login 'waking' line, GitHub Actions keep-warm every 10 min (first run passed). Live sample numbers re-checked identical. Not measured: cold start before/after (local Docker test blocked by old Neon password in secrets/.env).
- NEXT FEATURE (planned, not built): grade card + GPA overview + marks-needed calculator + PP (0-credit) grades. Full plan with questions for the student: plan/GRADES-PLAN.md. Quick fact: 'PP' import error comes from importer/ImportService.grade() + gpa/domain/GradeScale (DB column already fits PP).
## Done 2026-12-19 afternoon
- T9: PP/NP grades for 0-credit courses (GradeScale, GpaMath, ImportService, photo prompt, docs, sample grades). 18 unit tests pass. Full GPA plan T10-T12 in plan/GPA-PLAN.md, waiting for the student's review + regulation details.
## Done 2026-12-19 evening (GPA plan T10-T12, built, NOT committed or pushed)
- Backend: running CGPA + per-semester cards (`GET /gpa`), degree target plan, planning settings, grading scheme (+ past-results check), marks import type, marks plan / marks needed, chat tools `marks_needed` / `marks_plan`, semester-scoped grade+marks replace. Migration `V2__gpa_planning.sql`.
- Frontend: GPA page rebuilt (overview, degree planner, marks planner, scheme editor); marks added to the import screens. Seen in headless Chrome at 1280 and 390 px against a throwaway Postgres.
- Tests: 137+ pass incl. 16 ApiFlowIT on a throwaway local Postgres (Docker). V2 has NOT been applied to Neon.
- Still needed from the student: the real BMSCE rules (CIE/SEE maxima, minimums, rounding, grade bands) entered in the Grading scheme panel, then "Check against my past results" must pass on their own marks.
- Calibration from the student's two real grade cards (sem 1: SGPA 9.90, sem 2: SGPA 9.05): all 14 graded rows are reproduced by the typical scheme (O from 90, A+ from exactly 80, A down to 70); both SGPAs match. The card prints the exam already scaled to 50. Still unconfirmed: B+/B/C/P edges, pass minimums, exam scaling/rounding, exam paper out of 100. PP courses have internals out of 100 (fixed: they no longer break planning). `MarksSchemeCalibrationTest` keeps this check without names or course codes. Import files for the student's own account are in `data/` (git-ignored).
## Done 2026-12-19 late (T13 corrected, not pushed)
- Student confirmed: 85% is the minimum requirement (exactly 85.0% is clear), 75% up to 85% can apply for HOD condonation, below 75% is not acceptable. Removed the strict-above maths; the clear line reuses canSkip / mustAttend with p = clear percent. Full check passes: 152 tests (DB tests on a throwaway Postgres, container removed), frontend build ok. Screens were checked in headless Chrome before this wording change, not after.
## Done 2026-12-19 evening (T14, built after the last push)
- Friend's timetable photo failed with "unknown subject code": timetable/attendance files now match or create subjects (SubjectResolver); attendance form prefilled from subjects without attendance; Your subjects rename panel; Welcome asks for attendance after a timetable. 169 backend tests pass; flow checked in headless Chrome.
## Done 2026-12-20 (presentation guide, not committed)
- docs/CampusMate-Presentation-Guide.pdf (24 pages, A4) for the 4-5 presenters: Harshit idea + demo, Hamdan frontend + hosting, Ishan backend + maths + AI, Hardik limitations + future, Jay (optional) rollout plan friends -> class -> department -> colleges. Source: docs/presentation-guide/guide.html + shots/ (real screenshots from the live site, guest demo account); facts in docs/PROJECT-CONTEXT.md. Build: python <skill>/scripts/build_pdf.py guide.html ../CampusMate-Presentation-Guide.pdf.
## Done 2026-12-20 (GPA page unreachable with grades only, not committed)
- Bug: a student who imported only a grade card was sent from /app/gpa to /app/welcome, because `hasData` (UserService.toDto) counts only subjects, baselines and attendance records. Fix: `/app/gpa` added to `onboardingFree` in frontend/src/app/AppShell.tsx. Frontend build passes; not yet pushed, so the live site still has the bug. Workaround until deployed: add one subject's attendance.
- Explained to the student: Today shows only attendance, timetable, deadlines and exams; CGPA/SGPA live on the GPA page. Idea not built: a CGPA card on Today.
## 2026-12-23 session note
- The student typed `/letter`, which is not an installed command, so nothing ran and no code was changed this session. Asked what they wanted (possibly a leave or condonation letter). No task ticked in plan/TASKS.md because none was finished.
## Done 2026-12-23 (product plan P0-P5 approved; P0.2 + P1.4 done)
- Plan: plan/TASKS.md section "Product plan: real students" (full text in the plan file; phases P0 setup, P1 speed, P2 trust/accounts, P3 ease of use, P4 retention, P5 growth).
- New Neon password works: scripts/check.sh passes (all ApiFlowIT on Neon, frontend build ok).
- Bug fixed: ApiFlowIT 401s because JwtService checked token expiry on the real clock while tests use a fixed 2026-12-19 clock. JwtService now uses the injected Clock (lesson added).
- P1.4: all pages lazy in main.tsx, login page preloads AppShell + Today, removed unused three/@react-three/gsap, 1-year cache header for /assets in vercel.json. Main bundle ~94 KB gzip.
- FINDING: live /api/health took 174 s (cold). Frontend waits only 90 s, so cold starts show as errors. GitHub keep-warm is not reliable.
## Done 2026-12-27 (P1.4 pushed as 190710e and live; P1.3 committed)
- P1.4 extras: missing /assets files are a real 404 (were index.html, which the new one-year header would have cached), an open tab reloads once after a deploy, PageErrorBoundary instead of a white page, menu stays visible while a page loads.
- P1.3: quick JVM compiler + class archive in backend/Dockerfile. Start-up CPU 44.9 s -> 16.3 s in Docker. Smoke test on a throwaway Postgres passed (demo, summary, timetable, GPA, chat, 401 without a token). Browser now waits 200 s for a sleeping server.
- Finding: GitHub keep-warm really runs every 4-7 h, so UptimeRobot (P1.2) is still the real fix for sleeping.
## Done 2026-12-27 later (P1.3 pushed as 333fe83; P1.5 committed)
- P1.5: a reload shows the last numbers at once with a "Last updated ..." note, skeleton cards instead of loading text, a failed refresh keeps the numbers and offers "Try again". 20 checks passed in headless Chrome against the real backend image with a simulated sleeping / failing / expired server.
- Limit: the login still ends when the tab closes, so this helps reloads only until P2.1 (stay signed in). P2.1 = change `loginStorage` in frontend/src/api/client.ts plus the token rules on the backend.
## Done 2026-12-27 evening (truthful login errors, pushed with P1.5)
- Found: the student saw "still starting" on every login. Most likely cause: a second Vercel project (campusmate-frontend.vercel.app) that the backend refuses. Login now says so and links to the main address; Mate only says "check the details" when the details are wrong. 10 checks passed in headless Chrome.
- Student to do: redirect campusmate-frontend.vercel.app to campusmate-app-silk.vercel.app in Vercel (Settings, Domains).
## Done 2026-12-27 night (database may sleep while the server is kept awake)
- Live cold start after P1.3: 100.8 s timed, 133+ s seen by the student. Making it faster is not enough; it must not sleep.
- Connection pool holds nothing when idle, so 24/7 pings do not use up Neon's free compute. 169 backend tests pass (24 on Neon).
- Student to do: UptimeRobot, HTTP(s), every 5 min, https://campusmate-01na.onrender.com/api/health. After a week, check Neon's usage page.
## 2026-12-27 late
- The student added the UptimeRobot monitor (P1.2); a 22-minute quiet check of the live server is running.
- P2.1 built as planned (plan/SIGNIN-PLAN.md): 179 backend tests pass in a Java 21 container with a throwaway Postgres (26 of them API tests); 55+ checks pass in headless Chrome, including closing and reopening the browser. security-reviewer: backend clean; 5 browser findings fixed and tested (a stale tab or late answer could mix two students on a shared computer, expired login still showed saved numbers, refused login stayed on screen, unticked logins out of step). Test on a throwaway Postgres (V4 must not reach Neon from the laptop).
## OPEN PROBLEM 2026-12-27: Render still ran an old backend after 67366a1
- Cause seen in the student's Render log: a Maven download failed (DependencyResolutionException in the package step). Fix pushed: `backend/docker-mvn.sh` retries, then uses Google's copy of Maven Central. Tested with Maven Central blocked.
- To confirm on the live site: `POST /api/auth/anything-new` must answer 401 (old code: 404).
- Unknown whether 333fe83 (faster start) and ff81054 (no idle connections) were live before, so measure the cold start again before judging P1.3.

## Done 2026-12-27 late (U1, branch feature/ui-refresh, not pushed)
- New look for the app frame and Today; the other pages still have the old layout. check.sh passes (179 tests, 26 ApiFlowIT on a throwaway Postgres). Seen in headless Chrome at 375, 768 and 1366 px; check-in and Undo tested against the real backend image.
- Next: the student looks at Today, then U2 and U3 (plan/TASKS.md).
## Next (product plan)
1. Student: add UptimeRobot monitor on https://campusmate-01na.onrender.com/api/health every 5 min (P1.2); ask friends for error screenshots (P1.1); decide main branch (P0.3).
2. After the P1.3 image is deployed: measure the live cold start (before: 174 s and 141 s). Then P2.5 (privacy and terms pages + consent at sign-up).

## Done 2026-12-28 (design previews, not committed)
- Dev-only gallery at http://localhost:5173/preview: 4 Today layouts, 3 homepages (one real 3D, about 281 KB gzip), 3 loading screens, scripted Mate chat. Code in `frontend/src/preview/`; three + @react-three/fiber added. Checked in headless Chrome (375 / 768 / 1366 px; homepages and loading screens not at every size); no errors; production build has no preview code. Not checked: real phone, smoothness.
- Next: student picks designs, then U5 (Mate). Student must put GROQ_API_KEY in secrets/.env and check the real daily limit.
- Problem found: default model `llama-3.3-70b-versatile` was retired for free Groq accounts on 2026-08-16 (Groq deprecations page), so live Mate has probably been on the keyword fallback (live server not checked). Plan: `openai/gpt-oss-120b`, backup `openai/gpt-oss-20b`; remove any GROQ_MODEL setting on Render.
## Done 2026-12-28 (new pages, chalkboard homepage, roll call loader; approved by the student and pushed to feature/demo-build)
- Pages in the option B style: Today, Attendance (register), Planner (wall calendar), Work (tickets), GPA overview.
- Homepage `frontend/src/landing/`: `dust.ts` (WebGL2 chalk engine, no 3D library), `scenes.ts` (drawings), `Landing.tsx`. Headline goes through three questions; story covers attendance, days off, CGPA, exam marks, deadlines, Mate. Its figures are the sample student's, copied from the backend's answers. About 3.5 KB compressed plus the shared engine.
- Loading `components/RollCall.tsx`: full screen when a page file takes over 0.4 s, or when the server is asleep and the page has nothing to read; otherwise the small WakeBanner.
- Checked: check.sh (179 tests, 0 skipped, throwaway Postgres); production build with the live security headers against the local backend, with a slow page file, a sleeping server, all pages at 1366 and 375 px, reduced motion. Not checked: a real phone.
- Next: U5 Mate. Groq facts: gpt-oss supports `reasoning_effort` low/medium/high and `include_reasoning`, not `reasoning_format`; use `max_completion_tokens`; no parallel tool calls. Needs GROQ_API_KEY in secrets/.env.
## Next
1. Student reviews the uncommitted GPA work (T10-T12 + calibration + marks fix), then commit and push feature/demo-build. The new backend applies migration V2 on its first start on Render; do NOT apply V2 to Neon from a laptop before that (the old backend would refuse to start).
2. Student drops data/my-grades.csv and data/my-marks.csv into Your data, then GPA page -> "Check against my past results" (expect all graded rows to match).
3. Student gives the remaining college rules (B+/B/C/P edges, SEE/total pass minimums, exam out of 100?, rounding, name of the not-passed grade, F in SGPA, medical/duty leave) so the scheme default can be confirmed.
4. Student turns on "My college has a condonation band" (clear at 85) in Your data and links each lab to its theory subject on Attendance. Add the lab attendance as its own subject (code + attended + held) first.
5. 375 px click-through of the other pages; Groq key test (T7b); docs/DEMO.md.
## Open problems
- Rotate the Neon password (it appeared once in a test log shown in the chat) and update secrets/.env.
- JAVA_HOME is `D:\` so javac rejects `--release 21`; use `C:\Program Files\Java\latest\jdk-27`.
- Stray file `D:\frontend_CLAUDE.md.bak` needs deleting by the student.
- College rules (from the student's own portal page, 2026-12-19): attendance per course: 85% is the minimum requirement; from 75% up to 85% the student can apply for condonation by the HOD (through the proctor); below 75% is not acceptable (not eligible in that course). Internals: at least 40% of the CIE in each course to be allowed to write the SEE. Integrated courses (theory + lab): both rules apply to each component separately. Still unknown: are medical/duty leaves counted as present? (default: leave = absent).
- Built 2026-12-19 (T13, not pushed): clear / needs condonation / not eligible zones (85% or more is clear), clear-line bunk counts, bunk planner stays clear by default, integrated courses as linked theory/lab subjects (weakest part decides). Migration V3.
- Deferred on purpose: R3F 3D homepage, Excel workbook template, college data link, reminders (docs/ROADMAP.md).
## Done 2026-12-28 (U5: new Mate)
- AI reads every message first (`openai/gpt-oss-120b`, backup `openai/gpt-oss-20b`), remembers the last 8 messages, answers in the student's style, data only when asked, unknown subjects ("DST") are asked about. New read-only tools: a day's timetable, marked history, holidays, rules. Buttons for marking are worded by Java and save nothing until tapped.
- `NumberCheck` stops any number, date or time Java did not return, also a number said about the wrong subject. Basic mode (no key, AI busy, daily limit) rewritten in Hinglish with typo tolerance.
- Checked: `scripts/check.sh` passes (205 tests, 0 skipped, throwaway Postgres); chat screen driven at 1366 and 375 px; no wrong number seen in about 40 real-AI messages. Not checked: 150 messages on the real AI, a real phone.
- Measured Groq limits on this key: 100 requests a day and 8,000 tokens a minute per model, shared by all students. A data question uses about 2 requests. Per-student limit: 20 AI messages a day (`CHAT_DAILY_PER_STUDENT`).
- Live on Render since the manual deploy on 2026-12-28 (the first try timed out on the health check although the app had started; the retry worked).
- Next: U2 (add, edit, delete deadlines and exams), then the rest of U3.
## Done 2026-12-28 (Mate answers in the student's language)
- `Lang` decides English, Hinglish or Hindi script from the message (short messages follow the chat, "reply in English" wins). The AI is told the language with every question and gets one rewrite if it answers in another. Basic mode has every reply in English and Hinglish.
- Fixed on the way: the AI misread the day planner ("attend all three", once even "skip" for a class that must not be skipped). Java now words single-day answers itself.
- Checked: `scripts/check.sh` passes (216 tests, 0 skipped), about 30 real-AI messages, chat screen at 1366 and 375 px in basic mode.
## Done 2026-12-28 (Mate: CGPA goals from results alone; pushed, needs a manual deploy on Render)
- Reported by the student: "maintain a cgpa of 9.5" answered "You have not added any marks yet" although the results were there. Mate used the internal-marks planner for every CGPA goal. New tool `cgpa_goal`: with internal marks of a running semester it gives exam marks per subject, otherwise the average SGPA for the rest of the degree from the results (`GpaService.degreePlan`, unchanged). Java words the answer in both modes.
- Checked: `scripts/check.sh` passes (219 tests, 0 skipped); real AI on fresh local accounts that have only results (9.75 and 7.50 CGPA); one figure confirmed by hand.
## Done 2026-12-29 (Mate's message box; not committed)
- The box grows with the text (several lines visible, then it scrolls). Enter sends and Shift + Enter makes a new line; on phones Enter makes a new line and the button sends. A count shows near the 500-letter limit.
- Checked in headless Chrome: chat page at 1366 and 375 px (touch) and the chat panel on Today; `scripts/check.sh` passes (219 tests, 0 skipped, throwaway Postgres). Removed a doubled focus outline. Not checked: a real phone.
## Done 2026-12-29 (U5e: Mate updates attendance after a tap; not committed)
- "dst 43/49, oops 13 out of 15", "49 me se 43", "ma'am gave me 3 classes in dst": Mate shows old and new figures with an Update button per subject; nothing is saved before the tap; Undo after it. A percentage alone gets a question for class counts. New: `POST /attendance/totals` and `/undo`, chat tool `offer_totals`, `TotalsUpdate` (maths), `TotalsText` (reading). No migration.
- Full totals count up to today (unmarked classes are taken as included, and Mate says so). Added classes keep the old date, so unmarked classes are still asked about.
- Safety: Java drops any number the student did not type; a reply that claims "updated" without a button is refused; stale buttons are refused (400); ownership tested.
- Checked: `scripts/check.sh` passes (259 tests, 0 skipped, throwaway Postgres); about 15 real-AI messages; tap and Undo in headless Chrome at 1366 and 375 px in basic mode. Not checked: a real phone, the live site.
- Next: commit, push, manual deploy on Render (backend first matters: the button needs the new endpoint), then U2.
## Done 2026-12-29 (U6.1: Mate counts classes; pushed, waits for the manual deploy on Render)
- New: last working day, lab rule (both saved after a tap, with Undo), class counts between dates, percentage + date to totals, classes left / best possible percent. Migration `V5__semester_end_and_lab_count.sql` (two added columns) has not run on Neon.
- Changes for existing students: periods of one lab that were both marked now count once. Saved totals do not change.
- Real AI and basic mode were tried with the same sentences; browser at 1366 and 375 px in basic mode (Save, Update, Undo, Today after the semester). Not checked: a real phone, the live site, the real student's timetable.
- Next: manual deploy on Render, then check the live site. Then U6.2.
## Done 2026-12-29 (P2.4, server side: delete my account)
- `POST /me/delete` with `{password}` (`user/AccountDeletion.java`). The database removes every row through ON DELETE CASCADE; no migration. A wrong password is 400, not 401, because the website signs out on 401. Limit: 10 tries per account in 15 minutes, kept in memory.
- A test fails if a new table with `user_id` forgets ON DELETE CASCADE.
- Fixed on the way: a login sent to `/auth/log%69n` skipped the per-network limit (70 of 70 tries got through in a test); `RateLimitFilter` now compares the decoded path.
- Checked: 297 backend tests pass (37 on a throwaway Postgres, Java 21 container), frontend build ok; the Docker image was built and driven over HTTP. Security review done. Needs a manual deploy on Render.
- Next for P2.4: a "Delete my account" button on Your data that asks for the password, then ends the login on this device.
