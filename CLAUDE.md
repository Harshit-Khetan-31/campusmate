# CampusMate: instructions for Claude Code

CampusMate is a student college-life assistant: a **3D scroll-animated website** (React) on top of a **Java Spring Boot backend**.
A student signs in, imports their own college data (CSV/Excel), and gets exact answers: attendance per subject, how many
classes they can safely skip, which days they can take fully off, what's due, next class, exams, and GPA targets. They can also
just ask in plain English in a chat box.

**Core promise: the AI understands, Java decides.** Every number shown to a student is computed by tested Java code from
their own data. The AI (if any) only turns questions into tool calls and Java's results into friendly sentences. It never
touches the database and never invents a number.

**Deadline: working, deployed demo by tomorrow morning.** One developer (the student) + you. Speed matters, but a demo that
shows a wrong attendance number is worse than a missing feature. Follow `plan/TASKS.md` in order and respect its cut line.

## Where each truth lives
| What | File |
|---|---|
| Task order, time boxes, cut line | `plan/TASKS.md` (tick boxes as you go) |
| What happened so far / next step | `plan/PROGRESS.md` |
| Why we chose X | `plan/DECISIONS.md` |
| Bugs we fixed and how not to repeat | `plan/LESSONS.md` |
| API between frontend and backend | `contracts/API.md` + `contracts/examples/*.json` (change here FIRST) |
| Data import formats (CSV/Excel columns) | `docs/DATA-FORMAT.md` + `sample-data/*.csv` |
| Attendance / planner / GPA maths | `.claude/skills/attendance-domain/SKILL.md` |
| 3D scroll homepage rules | `.claude/skills/scroll-3d/SKILL.md` + `frontend/CLAUDE.md` |
| Java rules | `.claude/skills/backend-conventions/SKILL.md` + `backend/CLAUDE.md` |
| Deployment | `docs/DEPLOY.md` |

## Stack (locked; ask before changing)
- **Backend:** Java 21, Spring Boot 3.5.x, Maven wrapper, Spring Web, Spring Security (JWT), Spring Data JPA, Validation,
  Flyway, PostgreSQL (Neon free tier, same DB for local dev and prod), Apache Commons CSV + Apache POI (Excel), JUnit 5.
  AI chat: plain `java.net.http.HttpClient` calling an OpenAI-compatible API (Groq free tier) with our own tool loop, plus a
  rule-based fallback that works with no API key. No Spring AI tonight (version churn risk); MCP endpoint is a stretch goal.
- **Frontend:** Vite + React + TypeScript, Tailwind CSS, React Three Fiber + @react-three/drei, GSAP + ScrollTrigger, Lenis
  smooth scroll, React Router, TanStack Query, Recharts. No UI kits that make it look templated.
- **Deploy (all free):** backend as Docker web service on Render (free; sleeps after 15 min idle, ~1 min wake-up),
  frontend as Render static site, database on Neon free plan. See `docs/DEPLOY.md`.

## Never break these
1. **Maths lives only in Java** (`backend/.../domain/`), with unit tests for every edge case in the attendance-domain skill.
   The frontend displays numbers; it never recalculates them.
2. **Integers for attendance maths** (attended, total, threshold percent). No `double` in the skip/recover formulas.
3. **A user only ever sees their own data.** The user id comes from the JWT, never from a request parameter or the AI.
4. **The AI never gets DB access.** It can only call the tools listed in `contracts/API.md` → "Chat tools", and every answer it
   gives must come from a tool result. If no API key or the call fails, use the rule-based fallback; never fake an AI reply.
5. **Secrets only in `secrets/.env`** (local) or Render/Neon dashboards (prod). Never in code, commits, logs or prompts.
6. **Contract first:** any API change goes into `contracts/API.md` and an example JSON before backend, then frontend.
7. **Honest UI copy:** label estimates as estimates, show "based on your imported data, confirm on the official portal"
   near attendance numbers. Never write "100% accurate", "guaranteed", "unbreakable".
8. **The 3D homepage must not block the app:** respect `prefers-reduced-motion`, cap pixel ratio, lazy-load the 3D scene, and
   keep a working non-3D fallback for weak devices.
9. Real student data stays on the student's own account. Demo with the student's own data or `sample-data/`; never commit
   real personal data (`data/` and `*.xlsx` outside `sample-data/` are git-ignored).

## Commands
- Check everything: `scripts/check.sh` (macOS/Linux/Git Bash) or `scripts\check.ps1` (Windows PowerShell)
- Backend: `cd backend && ./mvnw spring-boot:run` · tests `./mvnw test` (Windows: `mvnw.cmd`)
- Frontend: `cd frontend && npm run dev` · build `npm run build`
- Slash commands: `/start`, `/task <id>`, `/checkpoint`, `/handoff`, `/review`, `/explain <file>`, `/import-check`, `/deploy`

## How to work with the student
- Start every session with `/start`. Work one task from `plan/TASKS.md` at a time.
- For anything touching maths, auth or the DB: show a short plan first and wait for "ok".
- A task is done only when `scripts/check.sh` passes. Then `/checkpoint` (commits, updates plan files).
- After each task, explain in 3 plain sentences what you built and one viva question about it.
- If you are unsure an API/library call exists in the version we use, follow `.claude/skills/verify-before-use/SKILL.md`.
- If the night is running late, follow the cut line in `plan/TASKS.md`; never skip tests for the maths.
