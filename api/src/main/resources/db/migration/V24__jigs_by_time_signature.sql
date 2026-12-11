-- Jigs split by time signature (builder note 37; Connor, 8 Dec 2026: "you generally wouldn't mix
-- these"): JIG becomes JIG_6_8, JIG_9_8 and JIG_12_8, as the marches are. Every tune or name typed
-- "jig" becomes a 6/8 jig (his answer); a piper retypes the 9/8s and 12/8s, and the catalogue is
-- corrected through the admin review as it goes.
UPDATE tune SET type = 'JIG_6_8' WHERE type = 'JIG';
UPDATE tune_name SET type = 'JIG_6_8' WHERE type = 'JIG';
UPDATE unlisted_tune_name SET type = 'JIG_6_8' WHERE type = 'JIG';
UPDATE tune_name_key SET type = 'JIG_6_8' WHERE type = 'JIG';
UPDATE format_slot SET type = 'JIG_6_8' WHERE type = 'JIG';
UPDATE plan_block SET tune_type = 'JIG_6_8' WHERE tune_type = 'JIG';

-- A piper's own usual length for a jig holds for all three, as the defaults do (1:05 each).
INSERT INTO usual_length (account_id, type, length_seconds)
SELECT account_id, new_type, length_seconds
FROM usual_length, (VALUES ('JIG_9_8'), ('JIG_12_8')) AS added(new_type)
WHERE type = 'JIG';
UPDATE usual_length SET type = 'JIG_6_8' WHERE type = 'JIG';

-- Proposals not yet confirmed, and kept ones Undo reads, name types in their JSON.
UPDATE assistant_proposal SET payload = replace(payload, '"JIG"', '"JIG_6_8"'), made = replace(made, '"JIG"', '"JIG_6_8"');
