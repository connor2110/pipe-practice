-- Tune lists a piper chose to share (Connor, 8 Dec 2026): with "Share this list to help improve
-- Birl" ticked, the file as sent and what the assistant made of it, so Connor can make imports
-- better from real lists. Kept only with that tick. It's the piper's: it goes with their account,
-- is in their data download, and they can delete their shared lists from Settings at any time.
CREATE TABLE shared_tune_list (
    id         BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id BIGINT       NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    shared_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    file_name  VARCHAR(200) NOT NULL,
    -- A PDF as sent; anything else as Birl read it (its text). One or the other.
    pdf        BYTEA,
    text       TEXT,
    -- The assistant's answer, and what it proposed (JSON).
    reply      TEXT         NOT NULL,
    proposals  TEXT         NOT NULL,
    CHECK ((pdf IS NULL) <> (text IS NULL))
);
CREATE INDEX shared_tune_list_account ON shared_tune_list (account_id);
