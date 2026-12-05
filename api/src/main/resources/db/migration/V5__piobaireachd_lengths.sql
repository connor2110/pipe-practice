-- The piper's own length for a short, medium or long piobaireachd (Connor, 5 Dec 2026): what a
-- new piobaireachd of that size starts with. Only the sizes the piper changed have a row; the rest
-- use the engine's 7, 12 and 20 minutes. Changing one never alters existing tunes.
CREATE TABLE piobaireachd_length (
    size           VARCHAR(10) PRIMARY KEY CHECK (size IN ('SHORT', 'MEDIUM', 'LONG')),
    length_seconds INTEGER     NOT NULL CHECK (length_seconds > 0)
);
