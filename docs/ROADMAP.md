# CampusMate roadmap (after the demo)

CampusMate is meant to become a real product that students use every day. This file lists everything we decided on but
did not build for the first demo (2026-12-19), grouped by phase. Each item says why it matters and the first step.

## Phase 1: make it real for a small group (first 2 weeks after the demo)

### 1. Real-data dry run with friends
- **Why:** the only way to learn whether the numbers and the flow match real college life.
- **First step:** add a short consent and privacy note on sign-up, a "delete all my data" button, and a feedback form;
  invite 5-10 friends, collect bugs in an issue list, fix, repeat.

### 2. College rule settings
- **Why:** colleges count attendance differently, and a wrong rule means wrong bunk advice.
- **What:** overall vs per-subject rule; medical/duty leave counted as present or not; labs counted as one class or two;
  condonation limits. Today the app uses fixed defaults: 75%, per subject, leave counted as absent.
- **First step:** a `college_rules` table per user (later per college), read by `AttendanceMath` callers; tests for each rule.

### 3. Data entry polish
- Excel workbook template (one sheet per type) if it was cut for the demo.
- Edit and undo for imported rows and check-ins (today only check-ins can be undone).
- More column aliases in `importer/ColumnAliases.java` for real portal exports.
- Later: read a timetable from a photo or PDF.

### 4. Reminders
- Evening "mark today's classes" nudge (first app open after 5 pm).
- Deadline and exam reminders by email, then push notifications once the app is a PWA.

## Phase 2: connect to the college

### 5. College data link (the big one)
- **Why:** students should not have to upload and tap forever; the college already has the data.
- **Option A, college admin role:** a `COLLEGE` user uploads the class attendance CSV daily; rows are matched to students by
  roll number; each student sees only their own rows.
- **Option B, read-only feed:** pull from the college ERP/portal export if the college allows it.
- **How it fits:** `attendance_records.source` already has the value `COLLEGE`. Student check-ins become "pending confirmation"
  until college data for that class arrives, and the college value wins on conflict.
- **First step:** talk to the college about what export they can give; design the roll-number mapping and consent.

## Phase 3: experience upgrades

### 6. Homepage, full 3D version
- React Three Fiber version of the chalkboard story (prototype: `docs/prototypes/chalkboard-homepage.html`) with real depth
  and lighting.
- Igloo-style post effects: chromatic aberration on fast scroll, dust/frost transitions between sections, particles that morph
  into "75%" and then the logo.
- Optional, opt-in sound: soft classroom ambience, chalk scratch while writing, a chat blip.

### 7. "Morning walk" papercraft world
- The second prototype (a student character walks to campus as you scroll and Mate waits at the gate).
- Reuse it as an onboarding story or as an alternate theme.

### 8. Mate's character
- A small animated friend avatar whose expression follows the attendance mood that Java computes
  (chill, careful, nudge, motivate, honest). No talking-face gimmick.

### 9. Mate's brain
- Groq LLM replies if they were cut for the demo (the rule-based Mate always stays as the fallback).
- English / Hinglish toggle in settings.
- Memory of recent chats per user.
- MCP endpoint so other AI tools can call the same Java tools (still with the user id from the login, never from the AI).

### 10. Insights
- Attendance trend chart per subject, GPA chart, semester planner, "safest day off this month" suggestions.

## Phase 4: production hardening

### 11. Accounts and security
- Password reset by email, refresh tokens, rate limiting on login and chat, audit log, account deletion.

### 12. Platform
- Installable PWA for phones.
- CORS list that also allows Vercel preview URLs.
- Always-on or paid hosting so the backend never sleeps; Neon backups; uptime monitoring and error tracking.

## Decisions on record
- **Supabase** was considered as the backend and not used: the maths must stay in tested Java (core promise and viva),
  and free Supabase projects pause after about 7 days of low activity. Neon is the database.
- **Hosting:** React on Vercel, Java backend on Render (Vercel has no Java runtime for a long-running Spring Boot server).
- **Look:** chalkboard. The first dark "frost & ember" mockups and the talking glass face were rejected. No emojis anywhere,
  no blue/purple "AI" colours.
