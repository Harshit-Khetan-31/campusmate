-- CampusMate schema v4: lets a student cancel every login at once (plan P2.1). Additive only.
-- Each token carries the version it was made with; raising the number here makes all older tokens invalid.
ALTER TABLE users ADD COLUMN token_version INT NOT NULL DEFAULT 0;
