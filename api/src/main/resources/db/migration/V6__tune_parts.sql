-- A tune remembers its parts (Connor, 5 Dec 2026), so Edit tune shows them next time. A
-- piobaireachd has none. Tunes added before this have none stored; the app works them out from
-- the length, as it did before.
ALTER TABLE tune ADD COLUMN parts SMALLINT CHECK (parts BETWEEN 1 AND 12);
ALTER TABLE tune ADD CONSTRAINT tune_piobaireachd_has_no_parts CHECK (type <> 'PIOBAIREACHD' OR parts IS NULL);
