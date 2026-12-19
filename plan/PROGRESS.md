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
## Next
1. No git remote yet: create a private GitHub repo and push feature/demo-build.
2. T6 deploy per docs/DEPLOY.md: Render Docker backend (Dockerfile verified locally), set FRONTEND_ORIGIN (https, no trailing slash), VITE_API_URL, tighten CSP connect-src.
3. 375 px mobile + reduced-motion click-through; Groq key test (T7b); docs/DEMO.md.
## Open problems
- Rotate the Neon password (it appeared once in a test log shown in the chat) and update secrets/.env.
- JAVA_HOME is `D:\` so javac rejects `--release 21`; use `C:\Program Files\Java\latest\jdk-27`.
- Stray file `D:\frontend_CLAUDE.md.bak` needs deleting by the student.
- College rules to confirm: 75% per subject? medical/duty leave counted as present? (defaults: 75%, per subject, leave = absent).
- Deferred on purpose: R3F 3D homepage, Excel workbook template, college data link, reminders (docs/ROADMAP.md).
