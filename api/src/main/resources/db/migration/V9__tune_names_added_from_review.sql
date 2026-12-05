-- Names added to the catalogue from the review of unlisted names, rather than loaded from the
-- private file: they live only in the database, so the review screen offers them as a download
-- to add to that file.
ALTER TABLE tune_name ADD COLUMN from_review BOOLEAN NOT NULL DEFAULT FALSE;
