-- The assistant's monthly allowance (DESIGN.md, "Locking it down", 8, and "The message bar"): how
-- many messages each piper has sent the assistant this month, and the tokens Claude used for them,
-- so the app can say how many are left and Connor can see what it costs. One row per piper per
-- month; it goes with their account, and is in their data download.
CREATE TABLE assistant_month (
    account_id    BIGINT  NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    -- The month's first day, in UK time.
    month         DATE    NOT NULL,
    messages      INTEGER NOT NULL DEFAULT 0 CHECK (messages >= 0),
    input_tokens  BIGINT  NOT NULL DEFAULT 0,
    output_tokens BIGINT  NOT NULL DEFAULT 0,
    PRIMARY KEY (account_id, month)
);
