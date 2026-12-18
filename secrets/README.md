# Secrets
- Fill `secrets/.env` from `.env.example`. The backend loads it at startup in local dev.
- In production, put the same names in Render -> your service -> Environment. Never paste values into chat, code or commits.
- `GROQ_MODEL`: copy an exact model id that supports tool calling from the Groq console (model names change often).
- **If a key leaks** (committed, pasted, screenshotted): revoke/rotate it immediately in Neon/Groq, change JWT_SECRET
  (logs everyone out), update Render env vars, and remove it from git history if it was pushed.
