# Decisions
- **Java + Spring Boot 3.5 (not Spring AI)** for tonight: stable, well-documented; AI via plain HttpClient + our own tool loop (also shows more Java). MCP endpoint later.
- **PostgreSQL on Neon** (not MySQL): free plan, no card, same DB local and prod, so no "works locally only" surprises.
- **Render** for backend (Docker) and static frontend: free; backend sleeps after 15 min idle (~1 min wake-up) → open the site before the demo.
- **Groq free tier** for chat (OpenAI-compatible, tool calling); **rule-based fallback** so the demo never depends on it.
- **React Three Fiber + GSAP ScrollTrigger + Lenis** for the 3D scroll homepage: most examples, fastest to build.
- **Integer attendance maths**, BigDecimal for GPA.
