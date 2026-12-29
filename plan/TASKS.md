# Tasks (tonight)
Time boxes assume starting ~19:30. Tick `[x]` when `scripts/check.sh` passes for the task. Ready prompts: `prompts/<id>.md`.

## Must have
- [ ] **T0 Setup (30 min)** accounts (GitHub, Render, Neon, Groq), repo, Spring Boot + Vite projects created, secrets/.env, Neon DB reachable, `/api/health` ok, frontend dev server ok.
- [x] **T1 Domain maths (60 min)** `AttendanceMath`, `SkipPlanner`, `GpaMath` as pure Java + JUnit edge cases (attendance-domain skill). Done 2026-12-18: 50 tests pass, incl. brute-force cross-check and the check-in ledger.
- [x] **T2 Data + import (75 min)** Flyway schema, entities, CSV/Excel importers (preview + commit), templates download, sample-data loads. *Verified on Neon and in the browser, 2026-12-18.*
- [x] **T3 Auth + API (60 min)** register/login JWT, demo user seed, all endpoints in contracts/API.md except chat, MockMvc ownership tests. *Verified on Neon and in the browser, 2026-12-18.*
- [x] **T4 App pages (120 min)** login, import wizard, dashboard (subject cards + status text + safe-to-skip), planner, today/timetable, deadlines & exams, GPA. *Verified on Neon and in the browser, 2026-12-18.*
- [x] **T5 3D homepage (120 min)** scroll story per scroll-3d skill, using references in docs/REFERENCES.md; reduced-motion + mobile fallback. *Verified on Neon and in the browser, 2026-12-18.*
- [x] **T6 Deploy (45 min)** *(done 2026-12-19: Vercel campusmate-app-silk + Render campusmate-01na + Neon, same-origin /api proxy)* Dockerfile, Render web service + static site, Neon prod DB, env vars, CORS, smoke test.
## Should have
- [ ] **T7 Chat (60 min)** rule-based chat first (works offline), then Groq tool-calling with fallback. *Rules engine + Groq engine written; review hardening done 2026-12-19 (number guard, arg clamps); chat tests pass with fake tools; Groq never called for real (no key yet).*
- [ ] **T8 Polish + demo prep (45 min)** empty/error states, red-teamer pass, docs/DEMO.md script, wake the Render service before demo.

## GPA planning (full plan and open questions: plan/GPA-PLAN.md)
- [x] **T9 PP grades (30 min)** PP/NP accepted for 0-credit pass/fail courses, never counted in SGPA/CGPA; PP with credits is a row error. *Done 2026-12-19: GpaMathTest + ImportGradesTest pass.*
- [x] **T10 Semester overview (90 min)** `GET /gpa` adds per-sem subjects, running CGPA, best sem; semester-scoped grade import (replace only the semesters in the file); grade-card UI. *Done 2026-12-19 (not pushed).*
- [x] **T11 Degree target planner (60 min)** required SGPA over the remaining semesters, max reachable / min guaranteed CGPA. *Done 2026-12-19 (not pushed).*
- [x] **T12 Marks needed per subject (3-4 h)** college rule table (not a trained model), checked against past marks; CIE import; exact per-subject SEE marks and cheapest grade plan. *Built 2026-12-19 with the typical 50 + 50 scheme as a placeholder: the student must enter their real BMSCE rules and run the past-results check before trusting it. Not pushed.*

- [x] **T13 Attendance zones + integrated courses** clear >=85 / condonation 75 up to 85 / not eligible <75; theory and lab linked as parts of one course, weakest part decides; planner stays clear by default. *Built 2026-12-19 (boundary + brute-force tests, 20 ApiFlowIT on a throwaway DB). Not pushed.*

- [x] **T14 Files in any order** timetable-first creates the subjects; attendance rows are prefilled from them; attendance-first subjects are matched by code, name, initials or start of name; "Your subjects" rename panel; welcome flow asks for attendance after a timetable. *Built 2026-12-19 (resolver + end-to-end tests).*
- [x] **T15 GPA page reachable with grades only (5 min)** `/app/gpa` is open before attendance exists, so a grade-card-only student is no longer sent to the welcome screen. *Fixed 2026-12-20 in AppShell.tsx, frontend build passes. Not pushed.*

## Product plan: real students (approved 2026-12-22; one task at a time, check.sh + /checkpoint each)
Order: P0 → P1.1-1.5 → P2.1, 2.5, 2.4, 2.3, 2.2, 2.7, 2.6, 2.8 → invite 5-10 friends → P3 → P4 → P5. Auth/DB/maths tasks: plan + "ok" first.
### P0 Finish what's open
- [x] **P0.1** GPA work (T10-T15) committed and pushed (178babd on origin/feature/demo-build).
- [x] **P0.2** (done 2026-12-23, check.sh passes against Neon) Student puts the new Neon password in `secrets/.env` (unblocks ApiFlowIT and local cold-start timing).
- [ ] **P0.3** Decide the main branch (repo has local `master`, remote only `feature/demo-build`), confirm Render/Vercel deploy from it, verify GPA-only fix live.
### P1 Speed and "server not found"
- [ ] **P1.1** Diagnose with 3-5 friends on different networks (screenshot errors, `nslookup` vercel.app / onrender.com).
- [x] **P1.2** (student added the monitor 2026-12-27) UptimeRobot/cron-job.org ping `https://campusmate-01na.onrender.com/api/health` every 5 min (student); keep GitHub cron as backup.
- [x] **P1.3** (done 2026-12-27: start-up CPU 44.9 s -> 16.3 s in Docker; live: 100.8 s, still too slow, so P1.2 matters most) Measure Java cold start in Docker (512 MB), then lazy init / CDS / TieredStopAtLevel=1; numbers in DECISIONS.md.
- [x] **P1.4** (done 2026-12-27) Lazy-load all app pages, drop unused three/drei/R3F, preload Today, cache headers for hashed assets.
- [x] **P1.5** (done 2026-12-27; pays off fully once P2.1 keeps students signed in) Skeleton cards + persisted last-known data ("last updated hh:mm") so returning students see numbers at once.
- [ ] **P1.6** (only if P1.1 shows DNS trouble or at public launch) own domain + Cloudflare DNS.
- [ ] **P1.7** (only if cold starts remain) Render Starter.
### P2 Trust, privacy, accounts (before inviting strangers)
- [x] **P2.1** (built 2026-12-27, plan/SIGNIN-PLAN.md) Stay signed in (localStorage + "keep me signed in", longer/rotating token, sign-out-this-device).
- [ ] **P2.2** Continue with Google (`POST /auth/google`, ID token verified against Google JWKS).
- [ ] **P2.3** Forgot password (hashed single-use token, 30 min, Brevo email, V3 migration).
- [ ] **P2.4** Delete my account. Server built 2026-12-29 (`POST /me/delete`, password typed again); still to do: the button on "Your data".
- [ ] **P2.5** /privacy and /terms pages + consent checkbox at sign-up.
- [ ] **P2.6** Weekly backups + one tested restore (docs/DEPLOY.md).
- [ ] **P2.7** Error tracking (Sentry free, PII scrubbed).
- [ ] **P2.8** Red-team + security review on the live site; fill docs/RED-TEAM.md.
### P3 Easy to use
- [ ] **P3.1** 3-step onboarding with progress bar (rule → subjects → mark today), first number in < 2 min.
- [ ] **P3.2** Edit/delete any imported row inline, with undo.
- [ ] **P3.3** Manual "Add" form for every data type.
- [ ] **P3.4** Empty states that teach (one sentence + one button).
- [ ] **P3.5** Friendly error sentence + next action for every API error code; forms keep input.
- [ ] **P3.6** Accessibility + responsive pass (360-1920 px), two-column Today on laptop.
- [ ] **P3.7** One Settings page (rule, notifications, account, export my data, delete account).
### P4 Reasons to come back
- [ ] **P4.1** PWA (manifest, icons, offline app shell, install prompt).
- [ ] **P4.2** Evening check-in reminder (web push / email) + streak computed in Java.
- [ ] **P4.3** Mate morning brief card on Today; English/Hinglish toggle.
- [ ] **P4.4** Insights: attendance trend, safest day off this month, CGPA card on Today (all numbers from Java).
- [ ] **P4.5** .ics calendar feed for exams and deadlines.
- [ ] **P4.6** Chalk micro-animations (reduced-motion safe, no emojis, no blue/purple).
- [ ] **P4.7** Share card + OpenGraph tags.
- [ ] **P4.8** "Something wrong?" feedback button + `feedback` table.
### P5 Growth
- [ ] **P5.1** Cookie-less analytics (visits → sign-up → first number → day-7 return).
- [ ] **P5.2** Invite codes for staged rollout.
- [ ] **P5.3** College rule presets (BMSCE first, once rules confirmed).
- [ ] **P5.4** College admin upload (after talking to the college).

## UI upgrade, then Mate (approved 2026-12-27, branch feature/ui-refresh, nothing pushed until the student says so)
- [x] **U1** Design base (readable chalk, wood / paper / sticky-note materials, icons, rings, sheets, toast with Undo, motion), new frame, new Today. *Student reviewed Today: icons good, attendance rings not; redesign in U1b.*
- [x] **U1b** Design choices made: Today option B (with Attendance, Planner, Work and GPA in the same style); Mate's tone, replies sized to the question; homepage = living chalkboard; loading = roll call. Preview gallery deleted. Order now: U5, then U2 and the rest of U3.
- [ ] **U2** Backend: add / edit / delete deadlines and exams, `GET /calendar?from&to` (contract first, ownership tests, no migration).
- [ ] **U3** The other pages: Attendance, Planner as a calendar, Timetable (new), Calendar (new), Work with add/edit, GPA, Your data, Welcome, Login.
- [x] **U4** Homepage + loading screen: chalk-dust board (replaces the 3D classroom idea), roll call loader, still version as the fallback.
- [x] **U5** (2026-12-28; about 40 real-AI and 110 basic-mode messages, not the planned 150 on the AI, because of the Groq limit) Mate understands any wording about the student's own data: AI first, chat memory, date and history tools, smarter number check, 150-question test list. Needs GROQ_API_KEY.
- [x] **U5b** (2026-12-28) Mate answers in the language the student types: English, Hinglish or Hindi script.
- [x] **U5c** (2026-12-28) Mate answers CGPA goals from results alone, no internal marks needed. Not deployed yet.
- [x] **U5d** (2026-12-29) Mate's message box shows several lines while typing.
- [x] **U5e** (2026-12-29) Mate updates attendance totals when told, after a confirm tap; undo; percent-only messages ask for class counts.
- [ ] **U6** Power Mate (plan approved 2026-12-29; each step tested and deployed on its own):
  - [x] **U6.1** (2026-12-29, pushed; live check open) Class counting: last working day, lab rule, counts between dates, percentage + date to class totals, classes left and best possible percent.
  - [ ] **U6.2** Work, exams, holidays and timetable changes through Mate and with buttons on the pages (takes in U2); undo stored on the server.
  - [ ] **U6.3** Marks, grades and rules changes through Mate.
  - [ ] **U6.4** Answers across sections: weekly plan, risks.

## ✂ Cut line (if it's past 04:30 and T4 isn't done)
Drop in this order: GPA page → trend chart → Groq AI (keep rule-based chat) → 3D sections 3–5 (keep hero + features).
Never drop: T1 tests, import, dashboard, ownership checks, deploy.
