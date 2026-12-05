-- The piper's own formats, fixed sets and session plans. The built-in formats
-- (MSR, Hornpipe & Jig) come from the engine and are not stored.

CREATE TABLE format (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL CHECK (btrim(name) <> '')
);

-- The tune type of each slot, in playing order.
CREATE TABLE format_slot (
    format_id BIGINT      NOT NULL REFERENCES format (id) ON DELETE CASCADE,
    position  INTEGER     NOT NULL CHECK (position >= 0),
    type      VARCHAR(20) NOT NULL,
    PRIMARY KEY (format_id, position)
);

CREATE TABLE fixed_set (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(200) NOT NULL CHECK (btrim(name) <> ''),
    in_rotation BOOLEAN      NOT NULL DEFAULT TRUE
);

-- A set's tunes in playing order. A tune in a set can't be deleted (RESTRICT).
CREATE TABLE fixed_set_tune (
    fixed_set_id BIGINT  NOT NULL REFERENCES fixed_set (id) ON DELETE CASCADE,
    position     INTEGER NOT NULL CHECK (position >= 0),
    tune_id      BIGINT  NOT NULL REFERENCES tune (id) ON DELETE RESTRICT,
    PRIMARY KEY (fixed_set_id, position)
);

-- Plans rotate in order of rotation_order (A, B, C, A...).
CREATE TABLE session_plan (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           VARCHAR(100) NOT NULL CHECK (btrim(name) <> ''),
    rotation_order INTEGER      NOT NULL UNIQUE
);

-- A plan's blocks in order. A block is one of four kinds:
--   FORMAT         a format (built-in id such as 'msr', or an own format's id as text)
--   TYPE           `size` tunes of one type (a set of 3/4s, a single piobaireachd)
--   ANY_FIXED_SET  whichever fixed set is most behind
--   FIXED_SET      one particular fixed set (RESTRICT: it can't be deleted while used)
CREATE TABLE plan_block (
    session_plan_id BIGINT      NOT NULL REFERENCES session_plan (id) ON DELETE CASCADE,
    position        INTEGER     NOT NULL CHECK (position >= 0),
    kind            VARCHAR(20) NOT NULL,
    format_id       VARCHAR(40),
    tune_type       VARCHAR(20),
    size            INTEGER CHECK (size > 0),
    fixed_set_id    BIGINT REFERENCES fixed_set (id) ON DELETE RESTRICT,
    count           INTEGER     NOT NULL CHECK (count > 0),
    PRIMARY KEY (session_plan_id, position),
    CHECK (
        (kind = 'FORMAT' AND format_id IS NOT NULL AND tune_type IS NULL AND size IS NULL AND fixed_set_id IS NULL)
        OR (kind = 'TYPE' AND tune_type IS NOT NULL AND size IS NOT NULL AND format_id IS NULL AND fixed_set_id IS NULL)
        OR (kind = 'ANY_FIXED_SET' AND format_id IS NULL AND tune_type IS NULL AND size IS NULL AND fixed_set_id IS NULL)
        OR (kind = 'FIXED_SET' AND fixed_set_id IS NOT NULL AND format_id IS NULL AND tune_type IS NULL AND size IS NULL)
    )
);
