# CampusMate

Ask your college anything. A 3D, scroll-animated web app with a Java backend that computes attendance, safe-to-skip counts,
full days off, deadlines, exams and GPA targets from a student's own data, with a plain-English chat on top.

- Frontend: React + Three.js (React Three Fiber) + GSAP ScrollTrigger + Lenis
- Backend: Java 21 + Spring Boot 3.5 + PostgreSQL (Neon)
- AI chat: OpenAI-compatible API (Groq free tier) with Java tool calling, plus a rule-based fallback
- Deploy: Render (backend + static site) + Neon (database), all free tiers

Start with `START-HERE.md`. Architecture: `docs/ARCHITECTURE.md`. API: `contracts/API.md`.

> Numbers are computed from the data you import. Always confirm attendance with your college's official portal.
