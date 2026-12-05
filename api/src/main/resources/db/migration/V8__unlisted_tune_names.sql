-- Tune names pipers add that the catalogue doesn't have (PLAN.md, "Learn from the names pipers
-- type"), so the most common can be checked and added to it. Only the name as first typed, its
-- type, how many times it was added and when last: never who added it.
CREATE TABLE unlisted_tune_name (
    -- The name lowercased, spaces collapsed and apostrophes made plain: one row per name however typed.
    name_key   VARCHAR(200) NOT NULL,
    type       VARCHAR(20)  NOT NULL,
    name       VARCHAR(200) NOT NULL CHECK (btrim(name) <> ''),
    times      INTEGER      NOT NULL CHECK (times > 0),
    last_added DATE         NOT NULL,
    PRIMARY KEY (name_key, type)
);
