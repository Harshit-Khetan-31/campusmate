# Frontend (Vite + React + TypeScript)
Read `../CLAUDE.md`, `.claude/skills/frontend-conventions/SKILL.md` and, for the homepage, `.claude/skills/scroll-3d/SKILL.md`.
Create: `npm create vite@latest frontend -- --template react-ts`, then add tailwindcss, three, @react-three/fiber,
@react-three/drei, gsap, lenis, react-router-dom, @tanstack/react-query, recharts. Verify versions before using APIs.

Routes: `/` 3D landing (lazy) · `/login` · `/app` dashboard · `/app/import` · `/app/planner` · `/app/timetable` ·
`/app/deadlines` · `/app/gpa` · `/app/chat` (also a floating chat button on every app page).
Env: `VITE_API_URL` (local http://localhost:8080/api; prod = Render backend URL + /api).
Dashboard first screen must answer in 3 seconds: "Am I safe in every subject, and where can I skip?"
Build: `npm run build` → `dist/` (Render static site, rewrite all routes to /index.html).
