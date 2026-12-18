# Lessons
(Symptom → cause → rule. One line per fixed bug.)
- Chalk box behind the hero text: SVG had class "ring", which Tailwind turns into a 1px box-shadow rectangle. Rule: never name custom classes after Tailwind utilities (ring, border, shadow, flex...); check with a headless screenshot.
