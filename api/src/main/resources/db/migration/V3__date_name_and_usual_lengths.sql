-- One date to be ready for at a time, with a name ("Winter competition"): both or neither.
ALTER TABLE settings ADD COLUMN target_name VARCHAR(100);
-- A date set before dates had names gets one, which the piper can change in Settings.
UPDATE settings SET target_name = 'My date' WHERE target_date IS NOT NULL;
ALTER TABLE settings ADD CONSTRAINT settings_target_named
    CHECK ((target_date IS NULL) = (target_name IS NULL));

-- The piper's own usual length for a tune type: what a new tune of that type starts with.
-- Only the types the piper changed have a row; the rest use the engine's default. Changing
-- one never alters existing tunes. A piobaireachd keeps short, medium and long.
CREATE TABLE usual_length (
    type           VARCHAR(20) PRIMARY KEY CHECK (type <> 'PIOBAIREACHD'),
    length_seconds INTEGER     NOT NULL CHECK (length_seconds BETWEEN 1 AND 3600) -- an hour at most
);

-- The piper's own length for a short, medium or long piobaireachd (Connor, 5 Dec 2026): what a
-- new piobaireachd of that size starts with. Only the sizes the piper changed have a row; the rest
-- use the engine's 7, 12 and 20 minutes. Changing one never alters existing tunes.
CREATE TABLE piobaireachd_length (
    size           VARCHAR(10) PRIMARY KEY CHECK (size IN ('SHORT', 'MEDIUM', 'LONG')),
    length_seconds INTEGER     NOT NULL CHECK (length_seconds BETWEEN 1 AND 3600) -- an hour at most
);
