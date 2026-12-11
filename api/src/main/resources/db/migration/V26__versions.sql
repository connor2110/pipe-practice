-- A version on each thing a piper edits (builder note 50, point 3): the app sends back the one it
-- was given, and a change made from an older one (another device saved first) is refused rather
-- than silently overwriting it. Starts at 0; Hibernate adds 1 with each change (@Version).
ALTER TABLE tune ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE fixed_set ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE format ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE session_plan ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE settings ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
