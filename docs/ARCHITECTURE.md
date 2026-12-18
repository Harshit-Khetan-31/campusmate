# Architecture
```
Browser (React + 3D landing)  --HTTPS+JWT-->  Spring Boot API (Java 21)  --JDBC-->  Neon Postgres
                                                   |
                                                   +--HTTPS--> Groq (optional, chat only; gets tool results, never DB access)
```
- Controllers → Services → Repositories; pure maths in `*.domain`.
- Chat: student message → ChatEngine (LLM or rules) → tool call → Java service for the signed-in user → reply.
- Hosting: Render static site (frontend), Render free web service in Docker (backend), Neon free Postgres.
