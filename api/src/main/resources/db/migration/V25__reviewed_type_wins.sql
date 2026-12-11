-- A type an admin sets on the review "instead" of the catalogue's (Connor, 11 Dec 2026: "If
-- someone changes the type on review screen then that should win"): the name's other types go,
-- and loading the private file at start doesn't bring them back.
ALTER TABLE tune_name ADD COLUMN replaces_others BOOLEAN NOT NULL DEFAULT FALSE;
