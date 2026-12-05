-- Several tunes of one type are one item (Connor, 5 Dec 2026; docs/PLAN.md section 9): a TYPE
-- block is one group of tunes, played one after another and dropped or kept whole on a short
-- night. A block saved as "count sets of size" becomes one set of size x count, at most 20 tunes
-- (the most a block takes, so the plan can still be saved again as it is).
UPDATE plan_block
SET size = LEAST(size * count, 20), count = 1
WHERE kind = 'TYPE' AND count > 1;
