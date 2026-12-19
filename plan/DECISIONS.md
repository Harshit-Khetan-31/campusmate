# Decisions
- **Java + Spring Boot 3.5 (not Spring AI)** for tonight: stable, well-documented; AI via plain HttpClient + our own tool loop (also shows more Java). MCP endpoint later.
- **PostgreSQL on Neon** (not MySQL): free plan, no card, same DB local and prod, so no "works locally only" surprises.
- **Render** for backend (Docker) and static frontend: free; backend sleeps after 15 min idle (~1 min wake-up) → open the site before the demo.
- **Groq free tier** for chat (OpenAI-compatible, tool calling); **rule-based fallback** so the demo never depends on it.
- **React Three Fiber + GSAP ScrollTrigger + Lenis** for the 3D scroll homepage: most examples, fastest to build.
- **Integer attendance maths**, BigDecimal for GPA.
- **Rate limits + guest cleanup (security review, 2026-12-19):** in-memory per-IP limits on /auth/demo (30/h), /auth/register (30/h), /auth/login (60/15 min), /import/photo (60/h); sized for a hostel sharing one public IP; guest accounts auto-deleted after 24 h. One backend instance only, so in-memory is enough; move to a shared store if we scale out.
- **Chat number guard:** every number in an AI reply must appear as a whole number in tool results, tool arguments or today's date; the student's own message no longer counts as evidence.
- **three.js packages kept installed but unused:** homepage is a CSS/canvas chalkboard scene (lazy-loaded, reduced-motion aware). R3F scene stays deferred in docs/ROADMAP.md.
