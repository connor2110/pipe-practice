-- A rest between every two items of a session (Connor, 5 Dec 2026; docs/PLAN.md section 9): one
-- length for all of them, 0 to 10 minutes in half minutes, 2 minutes unless the piper changes it,
-- and 0 for none. Rests count towards the session's time; they are never logged.
ALTER TABLE settings ADD COLUMN rest_seconds INTEGER NOT NULL DEFAULT 120
    CHECK (rest_seconds BETWEEN 0 AND 600 AND rest_seconds % 30 = 0);
