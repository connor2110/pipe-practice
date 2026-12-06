-- Several tunes of one type are one item (Connor, 5 Dec 2026; docs/PLAN.md section 9): a TYPE
-- block is one group of tunes, played one after another and dropped or kept whole on a short
-- night. A block saved as "count sets of size" becomes one set of size x count, at most 20 tunes
-- (the most a block takes, so the plan can still be saved again as it is). Piobaireachd are the
-- exception: each is an item of its own (section 5, rule 4: a short night drops the second
-- piobaireachd and keeps the first), so a piobaireachd block becomes size x count of size 1.
UPDATE plan_block
SET size = LEAST(size * count, 20), count = 1
WHERE kind = 'TYPE' AND tune_type <> 'PIOBAIREACHD' AND count > 1;

UPDATE plan_block
SET count = LEAST(size * count, 20), size = 1
WHERE kind = 'TYPE' AND tune_type = 'PIOBAIREACHD' AND size > 1;
