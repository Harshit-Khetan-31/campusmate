-- CampusMate schema v1. Every table has user_id so every query can be scoped to the signed-in user.
-- Attendance counts are integers; GPA inputs are integer credits + letter grades.

CREATE TABLE users (
    id                BIGSERIAL PRIMARY KEY,
    name              VARCHAR(100) NOT NULL,
    email             VARCHAR(255) NOT NULL UNIQUE,
    password_hash     VARCHAR(100) NOT NULL,
    threshold_percent INT          NOT NULL DEFAULT 75 CHECK (threshold_percent BETWEEN 50 AND 100),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE subjects (
    id       BIGSERIAL PRIMARY KEY,
    user_id  BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code     VARCHAR(20)  NOT NULL,
    name     VARCHAR(120) NOT NULL,
    credits  INT          NOT NULL DEFAULT 0 CHECK (credits >= 0),
    faculty  VARCHAR(120),
    UNIQUE (user_id, code)
);

CREATE TABLE timetable_slots (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    weekday      VARCHAR(10) NOT NULL CHECK (weekday IN ('MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY')),
    start_time   TIME        NOT NULL,
    end_time     TIME        NOT NULL,
    subject_code VARCHAR(20) NOT NULL,
    room         VARCHAR(40),
    kind         VARCHAR(10) NOT NULL DEFAULT 'LECTURE' CHECK (kind IN ('LECTURE','LAB','TUTORIAL')),
    CHECK (end_time > start_time)
);
CREATE INDEX idx_timetable_user ON timetable_slots (user_id, weekday);

-- Baseline totals as the portal shows them on a date. Live numbers = baseline + check-ins after as_of.
CREATE TABLE attendance_summary (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    subject_code VARCHAR(20) NOT NULL,
    attended     INT         NOT NULL CHECK (attended >= 0),
    total        INT         NOT NULL CHECK (total >= 0),
    as_of        DATE        NOT NULL,
    CHECK (attended <= total),
    UNIQUE (user_id, subject_code)
);

-- One row per class held: from a daily import, a one-tap check-in, a chat confirm button, or (later) the college.
CREATE TABLE attendance_records (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    class_date   DATE        NOT NULL,
    subject_code VARCHAR(20) NOT NULL,
    slot_start   TIME,
    status       VARCHAR(10) NOT NULL CHECK (status IN ('PRESENT','ABSENT','LEAVE','CANCELLED')),
    source       VARCHAR(10) NOT NULL CHECK (source IN ('IMPORT','CHECKIN','CHAT','COLLEGE')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- the same class can never be counted twice (NULL slot_start counts as one value)
    UNIQUE NULLS NOT DISTINCT (user_id, class_date, subject_code, slot_start)
);

CREATE TABLE holidays (
    id       BIGSERIAL PRIMARY KEY,
    user_id  BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day      DATE         NOT NULL,
    name     VARCHAR(120) NOT NULL,
    UNIQUE (user_id, day)
);

CREATE TABLE deadlines (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    title        VARCHAR(200) NOT NULL,
    subject_code VARCHAR(20),
    due_date     DATE         NOT NULL,
    done         BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_deadlines_user ON deadlines (user_id, due_date);

CREATE TABLE exams (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    subject_code VARCHAR(20)  NOT NULL,
    name         VARCHAR(120) NOT NULL,
    exam_date    DATE         NOT NULL,
    start_time   TIME,
    room         VARCHAR(40)
);
CREATE INDEX idx_exams_user ON exams (user_id, exam_date);

CREATE TABLE grades (
    id           BIGSERIAL PRIMARY KEY,
    user_id      BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    semester     INT         NOT NULL CHECK (semester >= 1),
    subject_code VARCHAR(20) NOT NULL,
    credits      INT         NOT NULL CHECK (credits >= 0),
    grade        VARCHAR(3)  NOT NULL,
    UNIQUE (user_id, semester, subject_code)
);
