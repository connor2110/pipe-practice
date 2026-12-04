-- The practice log: what was played, tune by tune. Written as the piper goes
-- (log as you go): a session is created when it starts and each tune is marked
-- played the moment it is ticked.

CREATE TABLE practice_session (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    date            DATE    NOT NULL,
    length_minutes  INTEGER CHECK (length_minutes > 0),
    -- The plan followed; null for an off-plan session. Not a foreign key: a deleted
    -- plan's sessions stay in the log, and the rotation starts again from the first plan.
    session_plan_id BIGINT
);
CREATE INDEX practice_session_date ON practice_session (date, id);

-- An item of a session: tunes played together, or a fixed set.
CREATE TABLE played_item (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    practice_session_id BIGINT  NOT NULL REFERENCES practice_session (id) ON DELETE CASCADE,
    position            INTEGER NOT NULL CHECK (position >= 0),
    -- Set only for a fixed set. A set with history can't be deleted: pause it instead.
    fixed_set_id        BIGINT REFERENCES fixed_set (id) ON DELETE RESTRICT,
    UNIQUE (practice_session_id, position)
);

-- Each tune of an item, played or not. A tune with history can't be deleted: pause it instead.
CREATE TABLE played_tune (
    played_item_id BIGINT  NOT NULL REFERENCES played_item (id) ON DELETE CASCADE,
    position       INTEGER NOT NULL CHECK (position >= 0),
    tune_id        BIGINT  NOT NULL REFERENCES tune (id) ON DELETE RESTRICT,
    played         BOOLEAN NOT NULL,
    PRIMARY KEY (played_item_id, position)
);
