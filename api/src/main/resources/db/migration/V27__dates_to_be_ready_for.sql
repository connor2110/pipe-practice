-- Several dates to be ready for (builder note 54; DESIGN.md, "Several dates to be ready for"): a
-- piper's list of dates instead of the one in settings. Each is a name and a day. It goes with
-- their account and is in their data download.
CREATE TABLE ready_date (
    id         BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id BIGINT       NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    name       VARCHAR(100) NOT NULL,
    day        DATE         NOT NULL,
    -- Changed with every save, as on everything else a piper edits (V26).
    version    BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX ready_date_account ON ready_date (account_id, day);

-- Each account's one date, if it had one, is its first in the list. The date and its name were
-- saved together (both or neither), but a name is required here, so one saved without is named.
INSERT INTO ready_date (account_id, name, day)
SELECT account_id, coalesce(nullif(btrim(target_name), ''), 'Date to be ready for'), target_date
FROM settings
WHERE target_date IS NOT NULL;

-- settings.target_date and target_name stay, and the API keeps them filled with the date in charge,
-- so the release before this one, and an app that hasn't reloaded, keep working (CLAUDE.md,
-- "Migrations only add"). They're dropped in a later release.
