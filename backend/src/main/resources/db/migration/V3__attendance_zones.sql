-- CampusMate schema v3: the college's attendance bands and integrated (theory + lab) courses (plan T13).
-- Additive only.

-- Null = no condonation band (one rule percent, as before). Set = "more than this percent is clear eligibility".
ALTER TABLE users ADD COLUMN clear_percent INT CHECK (clear_percent BETWEEN 51 AND 100);

-- An integrated course is tracked as one subject per component, linked to its main subject.
-- component_of = code of the main subject (null for a normal subject); part = THEORY or LAB.
ALTER TABLE subjects ADD COLUMN component_of VARCHAR(20);
ALTER TABLE subjects ADD COLUMN part VARCHAR(6) CHECK (part IN ('THEORY', 'LAB'));
