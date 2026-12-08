-- Archiving (builder note 33, Connor, 8 Dec 2026: "it's not so much deleting, more archiving";
-- "Yes, archive everywhere"). The screens and the assistant archive a tune, fixed set, format or
-- plan: it leaves the lists and recommendations but is kept whole, and can be restored. Only the
-- account is truly deleted. Rows already marked deleted stay deleted.
ALTER TABLE tune ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE fixed_set ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE format ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE session_plan ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
