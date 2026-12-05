-- Tune keys, a setting under Advanced (Connor, 5 Dec 2026): a tune's key as pipers name it, and
-- among tunes equally behind an item prefers one in a key it hasn't got yet.
ALTER TABLE settings ADD COLUMN tune_keys BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tune ADD COLUMN key VARCHAR(10) CHECK (key IN ('A', 'D', 'B_MINOR', 'G'));

-- Birl learns keys from pipers: each time a tune is saved in a key, that's a vote for that key
-- for its name (however it's typed) and type. A name the pipers agree on is suggested in that key.
-- Only counts, never who.
CREATE TABLE tune_name_key (
    name_key VARCHAR(200) NOT NULL,
    type     VARCHAR(20)  NOT NULL,
    key      VARCHAR(10)  NOT NULL CHECK (key IN ('A', 'D', 'B_MINOR', 'G')),
    votes    INTEGER      NOT NULL CHECK (votes > 0),
    PRIMARY KEY (name_key, type, key)
);
