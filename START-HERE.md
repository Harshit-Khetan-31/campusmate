# Start here (10 minutes)

**CampusMate** = 3D scroll website (React) + Java Spring Boot backend that turns a student's own college data into exact
answers: attendance, safe-to-skip, full days off, next class, deadlines, exams, GPA targets, and a chat box.

## 1. Install (once)
- Java 21 (Eclipse Temurin) · Node.js 20+ · Git · Claude Code
- Free accounts: GitHub, Render (render.com), Neon (neon.com), Groq (console.groq.com, optional for AI chat)

## 2. Secrets
Copy `secrets/.env.example` to `secrets/.env` and fill it (see `secrets/README.md`). Never commit it.

## 3. Run
```
cd backend && ./mvnw spring-boot:run      # http://localhost:8080/api/health
cd frontend && npm install && npm run dev # http://localhost:5173
```

## 4. Work
Open a terminal in the project folder, run `claude`, then type `/start`.
Follow `plan/TASKS.md` top to bottom. Each task has a ready prompt in `prompts/`.

## 5. Your data
Put your own CSV/Excel exports in `data/` (git-ignored). Formats: `docs/DATA-FORMAT.md`. Examples: `sample-data/`.
