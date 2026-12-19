# Lessons
(Symptom → cause → rule. One line per fixed bug.)
- Chalk box behind the hero text: SVG had class "ring", which Tailwind turns into a 1px box-shadow rectangle. Rule: never name custom classes after Tailwind utilities (ring, border, shadow, flex...); check with a headless screenshot.
- Login/demo failed on hostel Wi-Fi: browser had to reach *.onrender.com (often blocked) and per-IP limits were tiny for a whole hostel behind one IP. Rule: call same-origin /api (Vercel proxies to Render), bundle fonts, size per-IP limits for shared NAT.
