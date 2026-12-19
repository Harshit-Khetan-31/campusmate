-- CampusMate schema v2: semester planning and "marks needed" (plan/GPA-PLAN.md, T11 and T12).
-- Additive only: the v1 app keeps working against this schema. All marks are integers.

ALTER TABLE users ADD COLUMN total_semesters INT NOT NULL DEFAULT 8 CHECK (total_semesters BETWEEN 1 AND 12);
ALTER TABLE users ADD COLUMN planned_credits INT CHECK (planned_credits BETWEEN 1 AND 60);

-- One editable grading scheme per student: how CIE + SEE marks turn into a grade at their college.
CREATE TABLE grading_schemes (
    id             BIGSERIAL PRIMARY KEY,
    user_id        BIGINT      NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    name           VARCHAR(80) NOT NULL,
    cie_max        INT         NOT NULL CHECK (cie_max BETWEEN 1 AND 200),
    see_raw_max    INT         NOT NULL CHECK (see_raw_max BETWEEN 1 AND 200),
    see_scaled_max INT         NOT NULL CHECK (see_scaled_max BETWEEN 0 AND 200),
    min_cie        INT         NOT NULL DEFAULT 0 CHECK (min_cie >= 0),
    min_see_raw    INT         NOT NULL DEFAULT 0 CHECK (min_see_raw >= 0),
    min_total      INT         NOT NULL DEFAULT 0 CHECK (min_total >= 0),
    see_rounding   VARCHAR(10) NOT NULL DEFAULT 'HALF_UP' CHECK (see_rounding IN ('NONE', 'UP', 'HALF_UP', 'DOWN'))
);

CREATE TABLE grade_bands (
    id        BIGSERIAL PRIMARY KEY,
    scheme_id BIGINT      NOT NULL REFERENCES grading_schemes (id) ON DELETE CASCADE,
    grade     VARCHAR(3)  NOT NULL,
    min_total INT         NOT NULL CHECK (min_total >= 0),
    points    INT         NOT NULL CHECK (points BETWEEN 0 AND 10),
    UNIQUE (scheme_id, grade)
);
CREATE INDEX idx_grade_bands_scheme ON grade_bands (scheme_id);

-- Marks per subject. see_raw and grade are filled once the exam is over (those rows check the scheme against reality).
CREATE TABLE subject_marks (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    semester     INT         NOT NULL CHECK (semester >= 1),
    subject_code VARCHAR(20) NOT NULL,
    credits      INT         NOT NULL CHECK (credits >= 0),
    cie_obtained INT         NOT NULL CHECK (cie_obtained >= 0),
    cie_max      INT         NOT NULL CHECK (cie_max >= 1),
    see_raw      INT CHECK (see_raw >= 0),
    grade        VARCHAR(3),
    UNIQUE (user_id, semester, subject_code)
);
CREATE INDEX idx_subject_marks_user ON subject_marks (user_id, semester);
