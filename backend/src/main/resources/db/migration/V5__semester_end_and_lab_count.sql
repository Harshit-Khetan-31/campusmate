-- CampusMate schema v5: counting classes up to a date (plan "power Mate", step 1). Additive only.

-- Last day with classes this semester. Null = not known.
ALTER TABLE users ADD COLUMN last_working_day DATE;
-- One lab session is normally one attendance, whatever its length. Some subjects count it as more.
ALTER TABLE subjects ADD COLUMN lab_counts_as INT NOT NULL DEFAULT 1 CHECK (lab_counts_as BETWEEN 1 AND 4);
