# Tasks (tonight)
Time boxes assume starting ~19:30. Tick `[x]` when `scripts/check.sh` passes for the task. Ready prompts: `prompts/<id>.md`.

## Must have
- [ ] **T0 Setup (30 min)** accounts (GitHub, Render, Neon, Groq), repo, Spring Boot + Vite projects created, secrets/.env, Neon DB reachable, `/api/health` ok, frontend dev server ok.
- [ ] **T1 Domain maths (60 min)** `AttendanceMath`, `SkipPlanner`, `GpaMath` as pure Java + JUnit edge cases (attendance-domain skill).
- [ ] **T2 Data + import (75 min)** Flyway schema, entities, CSV/Excel importers (preview + commit), templates download, sample-data loads.
- [ ] **T3 Auth + API (60 min)** register/login JWT, demo user seed, all endpoints in contracts/API.md except chat, MockMvc ownership tests.
- [ ] **T4 App pages (120 min)** login, import wizard, dashboard (subject cards + status text + safe-to-skip), planner, today/timetable, deadlines & exams, GPA.
- [ ] **T5 3D homepage (120 min)** scroll story per scroll-3d skill, using references in docs/REFERENCES.md; reduced-motion + mobile fallback.
- [ ] **T6 Deploy (45 min)** Dockerfile, Render web service + static site, Neon prod DB, env vars, CORS, smoke test.
## Should have
- [ ] **T7 Chat (60 min)** rule-based chat first (works offline), then Groq tool-calling with fallback.
- [ ] **T8 Polish + demo prep (45 min)** empty/error states, red-teamer pass, docs/DEMO.md script, wake the Render service before demo.

## ✂ Cut line (if it's past 04:30 and T4 isn't done)
Drop in this order: GPA page → trend chart → Groq AI (keep rule-based chat) → 3D sections 3–5 (keep hero + features).
Never drop: T1 tests, import, dashboard, ownership checks, deploy.
