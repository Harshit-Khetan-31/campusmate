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
- [ ] **T10 Semester overview (90 min)** `GET /gpa` adds per-sem subjects, running CGPA, best sem; semester-scoped grade import (replace only the semesters in the file); grade-card UI.
- [ ] **T11 Degree target planner (60 min)** required SGPA over the remaining semesters, max reachable / min guaranteed CGPA.
- [ ] **T12 Marks needed per subject (3-4 h)** college rule table (not a trained model), checked against past marks; CIE import; exact per-subject SEE marks and cheapest grade plan. Needs the BMSCE regulation details first.

## ✂ Cut line (if it's past 04:30 and T4 isn't done)
Drop in this order: GPA page → trend chart → Groq AI (keep rule-based chat) → 3D sections 3–5 (keep hero + features).
Never drop: T1 tests, import, dashboard, ownership checks, deploy.
