-- A key the app sends with each session it starts (release 2, now that the app retries while
-- offline). A repeat of the same start, such as a retry after the connection dropped before the
-- answer came back, gets the session already in the log rather than a second one. Null for a
-- session started without one; PostgreSQL lets any number of rows leave it null.
ALTER TABLE practice_session ADD COLUMN start_key VARCHAR(64);
CREATE UNIQUE INDEX practice_session_start_key ON practice_session (start_key);
