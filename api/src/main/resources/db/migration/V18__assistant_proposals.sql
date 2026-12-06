-- The assistant's proposals (PLAN.md release 6; DESIGN.md, "Locking it down": every change is
-- confirmed). The assistant only proposes; a proposal is kept here until the piper says yes, when
-- Birl's own code makes the change and notes what it made, so Undo can take it back. Each is the
-- piper's (AccountScope), and goes with their account. The uploaded file itself is never kept.
CREATE TABLE assistant_proposal (
    id          UUID PRIMARY KEY,
    account_id  BIGINT      NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    kind        VARCHAR(20) NOT NULL,
    -- What it would do, as JSON; and, once done, what it made (the ids Undo takes back).
    payload     TEXT        NOT NULL,
    made        TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    applied_at  TIMESTAMPTZ,
    undone_at   TIMESTAMPTZ,
    CHECK (undone_at IS NULL OR applied_at IS NOT NULL)
);
CREATE INDEX assistant_proposal_account ON assistant_proposal (account_id, created_at);
