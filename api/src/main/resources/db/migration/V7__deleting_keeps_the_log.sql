-- Deleting a tune or a fixed set (Connor's decision): it leaves the repertoire, and a tune leaves
-- any fixed set it is in, but the log keeps its entries, so the nights it was played on still
-- count towards the streak. One the log mentions is marked deleted rather than removed, since the
-- log points at it; the app never shows it again. One the log never mentions is removed.
ALTER TABLE tune ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE fixed_set ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE;
