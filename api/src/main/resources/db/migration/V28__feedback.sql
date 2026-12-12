-- Send Feedback, from Settings (builder note 63): what a piper wrote to Connor, with the app's
-- version. It's the piper's: it goes with their account and is in their data download. Connor reads
-- it in the Admin tab and marks it done (read_at), which keeps it. Only adds (CLAUDE.md, "Migrations
-- only add").
CREATE TABLE feedback (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id  BIGINT      NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    words       TEXT        NOT NULL CHECK (btrim(words) <> '' AND char_length(words) <= 2000),
    sent_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    app_version VARCHAR(40),
    read_at     TIMESTAMPTZ
);
CREATE INDEX feedback_account_sent ON feedback (account_id, sent_at);
CREATE INDEX feedback_unread ON feedback (sent_at) WHERE read_at IS NULL;
