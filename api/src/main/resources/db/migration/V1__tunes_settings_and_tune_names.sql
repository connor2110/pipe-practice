-- The piper's tunes, their settings, and the catalogue of tune names the app
-- suggests while a name is typed. One piper, no sign-in yet (release 3 adds
-- owners).

-- Tune types are the engine's TuneType names, such as MARCH_2_4 or PIOBAIREACHD.
CREATE TABLE tune (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           VARCHAR(200)  NOT NULL CHECK (btrim(name) <> ''),
    type           VARCHAR(20)   NOT NULL,
    length_seconds INTEGER       NOT NULL CHECK (length_seconds > 0),
    notes          VARCHAR(2000) NOT NULL DEFAULT '',
    in_rotation    BOOLEAN       NOT NULL DEFAULT TRUE
);

-- One row: the usual session length and the optional target date.
CREATE TABLE settings (
    id            SMALLINT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    usual_minutes INTEGER NOT NULL CHECK (usual_minutes > 0),
    target_date   DATE
);
INSERT INTO settings (id, usual_minutes) VALUES (1, 30);

-- Well-known tune names, shipped with the app (never what users typed). A
-- later migration loads the list.
CREATE TABLE tune_name (
    id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(200) NOT NULL CHECK (btrim(name) <> ''),
    type VARCHAR(20)  NOT NULL,
    UNIQUE (name, type)
);
