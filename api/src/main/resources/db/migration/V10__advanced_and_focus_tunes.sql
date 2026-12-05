-- Advanced, a setting that brings in focus tunes and, later, warm-up blocks and tune keys
-- (Connor, 5 Dec 2026). A focus tune comes up about twice as often as the rest of its type, while
-- Advanced is on; turned off, every tune of a type gets an even share again.
ALTER TABLE settings ADD COLUMN advanced BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tune ADD COLUMN focus BOOLEAN NOT NULL DEFAULT FALSE;
