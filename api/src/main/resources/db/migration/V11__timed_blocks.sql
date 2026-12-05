-- A timed block in a session plan, such as a warm-up or technique (with Advanced on; Connor, 5 Dec
-- 2026): the piper's own name for it and how many minutes. It counts towards the session's time
-- but isn't logged or balanced, so it needs nothing else.
ALTER TABLE plan_block ADD COLUMN label VARCHAR(40) CHECK (btrim(label) <> '');
ALTER TABLE plan_block ADD COLUMN minutes INTEGER CHECK (minutes BETWEEN 1 AND 60);

-- The rule of which fields each kind uses, unnamed in V2, is found by what it says and replaced.
DO $$
DECLARE
    rule TEXT;
BEGIN
    SELECT conname INTO rule FROM pg_constraint
    WHERE conrelid = 'plan_block'::regclass AND contype = 'c' AND pg_get_constraintdef(oid) LIKE '%ANY_FIXED_SET%';
    EXECUTE format('ALTER TABLE plan_block DROP CONSTRAINT %I', rule);
END $$;

ALTER TABLE plan_block ADD CONSTRAINT plan_block_kind_fields CHECK (
    (kind = 'FORMAT' AND format_id IS NOT NULL AND tune_type IS NULL AND size IS NULL AND fixed_set_id IS NULL
        AND label IS NULL AND minutes IS NULL)
    OR (kind = 'TYPE' AND tune_type IS NOT NULL AND size IS NOT NULL AND format_id IS NULL AND fixed_set_id IS NULL
        AND label IS NULL AND minutes IS NULL)
    OR (kind = 'ANY_FIXED_SET' AND format_id IS NULL AND tune_type IS NULL AND size IS NULL AND fixed_set_id IS NULL
        AND label IS NULL AND minutes IS NULL)
    OR (kind = 'FIXED_SET' AND fixed_set_id IS NOT NULL AND format_id IS NULL AND tune_type IS NULL AND size IS NULL
        AND label IS NULL AND minutes IS NULL)
    OR (kind = 'TIMED' AND label IS NOT NULL AND minutes IS NOT NULL AND format_id IS NULL AND tune_type IS NULL
        AND size IS NULL AND fixed_set_id IS NULL)
);
