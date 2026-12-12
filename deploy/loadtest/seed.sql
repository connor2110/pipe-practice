-- Made-up pipers for the load test (deploy/loadtest/README.md). Nothing here is anyone's real
-- practice: the names are invented and the log is generated.
--
-- Defines pg_temp.seed_load_test_pipers(pipers), which adds that many pipers to an empty database
-- the API has already migrated, each signed up through "Google" as loadtest-1, loadtest-2, ... (the
-- load test signs them in by that subject; deploy/loadtest/api.Dockerfile). Each gets:
--   - 30 to 60 tunes across the types, a few piobaireachd among them
--   - 3 fixed sets and 3 session plans
--   - about a year of sessions: most nights (4 in 5), 4 to 8 items each, nearly every tune ticked
-- run.sh pipes this file and "SELECT pg_temp.seed_load_test_pipers(200);" into psql. It's a function
-- in pg_temp, gone when the connection closes, so it leaves nothing in the schema. Set-based, so 200
-- pipers take seconds, not minutes. Deterministic: the same pipers every run.
--
-- It writes the tables directly, so a migration that changes them can break it:
-- loadtest/src/test/.../LoadTestDatabaseTest seeds a few pipers on the real schema in CI.

-- A steady, non-negative number from some text: the seed's "random" choices, the same every run.
CREATE FUNCTION pg_temp.lt_hash(words TEXT) RETURNS BIGINT
LANGUAGE sql IMMUTABLE AS $$ SELECT abs(hashtext(words)::BIGINT) $$;

CREATE FUNCTION pg_temp.seed_load_test_pipers(pipers INTEGER) RETURNS TEXT
LANGUAGE plpgsql AS $seed$
DECLARE
    sessions BIGINT;
    tunes_played BIGINT;
BEGIN
    IF EXISTS (SELECT 1 FROM account WHERE subject LIKE 'loadtest-%') THEN
        RAISE EXCEPTION 'Load-test pipers are here already: seed an empty database (run.sh starts afresh).';
    END IF;

    -- The pipers: how many tunes each has (30 to 60) and their usual session (30, 45 or 60 minutes).
    CREATE TEMP TABLE lt_piper ON COMMIT DROP AS
    SELECT n, 30 + (n * 7) % 31 AS tune_count, (ARRAY[30, 45, 60])[1 + n % 3] AS usual_minutes, NULL::BIGINT AS account_id
    FROM generate_series(1, pipers) AS n;

    INSERT INTO account (provider, subject, email, name)
    SELECT 'GOOGLE', 'loadtest-' || n, 'loadtest-' || n || '@loadtest.invalid', 'Load-test piper ' || n
    FROM lt_piper ORDER BY n;
    UPDATE lt_piper p SET account_id = a.id FROM account a WHERE a.provider = 'GOOGLE' AND a.subject = 'loadtest-' || p.n;

    INSERT INTO settings (account_id, usual_minutes)
    SELECT account_id, usual_minutes FROM lt_piper;

    -- A repertoire in a cycle of 15 types, so even 30 tunes have every common type at least twice.
    CREATE TEMP TABLE lt_cycle (slot INTEGER PRIMARY KEY, type VARCHAR(20), length_seconds INTEGER, parts INTEGER,
                                nouns TEXT[]) ON COMMIT DROP;
    INSERT INTO lt_cycle VALUES
        (0, 'MARCH_2_4', 110, 4, ARRAY['Gathering', 'Welcome', 'Farewell', 'Highlanders']),
        (1, 'STRATHSPEY', 65, 4, ARRAY['Lassie', 'Braes', 'Wedding', 'Ploughman']),
        (2, 'REEL', 50, 4, ARRAY['Reel', 'Ferry', 'Fiddler', 'Mill Lade']),
        (3, 'MARCH_6_8', 95, 4, ARRAY['Pipers', 'Volunteers', 'Homecoming', 'Rant']),
        (4, 'HORNPIPE', 95, 4, ARRAY['Hornpipe', 'Sailor', 'Harbour', 'Lantern']),
        (5, 'JIG_6_8', 65, 4, ARRAY['Jig', 'Ceilidh', 'Ferryman', 'Fair']),
        (6, 'MARCH_3_4', 70, 2, ARRAY['Shore', 'Hills', 'Bridge', 'Bay']),
        (7, 'SLOW_AIR', 105, 2, ARRAY['Lullaby', 'Air', 'Song', 'Lament']),
        (8, 'MARCH_2_4', 110, 4, ARRAY['Games', 'Muster', 'Parade', 'Gate']),
        (9, 'STRATHSPEY', 65, 4, ARRAY['Bonnet', 'Toast', 'Dancers', 'Kirk']),
        (10, 'REEL', 50, 4, ARRAY['Bothy', 'Weaver', 'Burn', 'Smiddy']),
        (11, 'MARCH_6_8', 95, 4, ARRAY['Crossing', 'Return', 'Road', 'Leaving']),
        (12, 'HORNPIPE', 95, 4, ARRAY['Quay', 'Anchor', 'Tide', 'Skipper']),
        (13, 'JIG_6_8', 65, 4, ARRAY['Wedding Jig', 'Spree', 'Fling', 'Market']),
        (14, 'PIOBAIREACHD', NULL, NULL, ARRAY['Lament for', 'Salute to', 'Gathering of', 'Praise of']);

    -- Tune k of piper n: a made-up place and a word for its type, so names are unique to the piper.
    CREATE TEMP TABLE lt_tune ON COMMIT DROP AS
    SELECT p.account_id, k,
           c.type,
           CASE WHEN c.type = 'PIOBAIREACHD' THEN c.nouns[1 + (k / 15) % 4] || ' ' || place.name
                ELSE place.name || ' ' || c.nouns[1 + (k / 15) % 4] END AS name,
           CASE WHEN c.type = 'PIOBAIREACHD' THEN (ARRAY[420, 720, 1200])[1 + (k / 15 + p.n) % 3]
                ELSE c.length_seconds + (k * 13 + p.n) % 21 - 10 END AS length_seconds,
           c.parts,
           NULL::BIGINT AS id, 0 AS kt, 0 AS nt
    FROM lt_piper p
    CROSS JOIN generate_series(0, p.tune_count - 1) AS k
    JOIN lt_cycle c ON c.slot = k % 15
    CROSS JOIN LATERAL (SELECT (ARRAY['Glen Orrin', 'Loch Aline', 'Strathfearn', 'Ben Cruach', 'Kyle of Dunmore',
            'Inverardle', 'Corrie Bheag', 'Dalmore', 'Achnaharra', 'Tullich', 'Craigellie', 'Balnagowan',
            'Rosemount', 'Kilbrannan', 'Druimfada'])[1 + (k + p.n * 4) % 15] AS name) AS place;

    INSERT INTO tune (account_id, name, type, length_seconds, parts)
    SELECT account_id, name, type, length_seconds, parts FROM lt_tune ORDER BY account_id, k;
    UPDATE lt_tune l SET id = t.id FROM tune t WHERE t.account_id = l.account_id AND t.name = l.name;
    -- Each tune's place among the piper's tunes of its type, and how many of that type they have.
    UPDATE lt_tune l SET kt = r.kt, nt = r.nt
    FROM (SELECT id, row_number() OVER (PARTITION BY account_id, type ORDER BY k) - 1 AS kt,
                 count(*) OVER (PARTITION BY account_id, type) AS nt FROM lt_tune) r
    WHERE r.id = l.id;
    CREATE INDEX ON lt_tune (account_id, k);
    CREATE INDEX ON lt_tune (account_id, type, kt);
    ANALYZE lt_tune;

    -- Three fixed sets, by tune k: an MSR, a hornpipe and jig, and an air with two 6/8s.
    CREATE TEMP TABLE lt_set_tune (set_no INTEGER, set_name VARCHAR(200), position INTEGER, k INTEGER) ON COMMIT DROP;
    INSERT INTO lt_set_tune VALUES
        (1, 'Competition MSR', 0, 0), (1, 'Competition MSR', 1, 1), (1, 'Competition MSR', 2, 2),
        (2, 'Hornpipe and Jig', 0, 4), (2, 'Hornpipe and Jig', 1, 5),
        (3, 'Air and 6/8s', 0, 7), (3, 'Air and 6/8s', 1, 3), (3, 'Air and 6/8s', 2, 18);

    CREATE TEMP TABLE lt_set ON COMMIT DROP AS
    SELECT DISTINCT p.account_id, s.set_no, s.set_name, NULL::BIGINT AS id FROM lt_piper p CROSS JOIN lt_set_tune s;
    INSERT INTO fixed_set (account_id, name) SELECT account_id, set_name FROM lt_set ORDER BY account_id, set_no;
    UPDATE lt_set l SET id = f.id FROM fixed_set f WHERE f.account_id = l.account_id AND f.name = l.set_name;
    INSERT INTO fixed_set_tune (fixed_set_id, position, tune_id)
    SELECT l.id, s.position, t.id
    FROM lt_set l
    JOIN lt_set_tune s ON s.set_no = l.set_no
    JOIN lt_tune t ON t.account_id = l.account_id AND t.k = s.k;

    -- Three session plans, in rotation.
    INSERT INTO session_plan (account_id, name, rotation_order)
    SELECT p.account_id, plan.name, plan.rotation_order
    FROM lt_piper p
    CROSS JOIN (VALUES ('MSR Night', 1), ('Light Music', 2), ('Piobaireachd Night', 3)) AS plan(name, rotation_order);

    INSERT INTO plan_block (session_plan_id, position, kind, format_id, tune_type, size, fixed_set_id, count)
    SELECT sp.id, b.position, b.kind, b.format_id, b.tune_type, b.size,
           CASE WHEN b.kind = 'FIXED_SET' THEN msr.id END, 1
    FROM session_plan sp
    JOIN lt_piper p ON p.account_id = sp.account_id
    JOIN lt_set msr ON msr.account_id = sp.account_id AND msr.set_no = 1
    JOIN (VALUES
            (1, 0, 'FORMAT', 'msr', NULL, NULL),
            (1, 1, 'TYPE', NULL, 'MARCH_6_8', 2),
            (1, 2, 'ANY_FIXED_SET', NULL, NULL, NULL),
            (1, 3, 'TYPE', NULL, 'SLOW_AIR', 1),
            (2, 0, 'FORMAT', 'hornpipe-and-jig', NULL, NULL),
            (2, 1, 'TYPE', NULL, 'MARCH_2_4', 2),
            (2, 2, 'TYPE', NULL, 'MARCH_3_4', 2),
            (2, 3, 'FIXED_SET', NULL, NULL, NULL),
            (3, 0, 'TYPE', NULL, 'PIOBAIREACHD', 1),
            (3, 1, 'TYPE', NULL, 'MARCH_2_4', 1),
            (3, 2, 'ANY_FIXED_SET', NULL, NULL, NULL))
        AS b(rotation_order, position, kind, format_id, tune_type, size) ON b.rotation_order = sp.rotation_order;

    -- About a year of nights: each of the last 365 days, skipping about one in five, one session each.
    INSERT INTO practice_session (account_id, date, length_minutes, session_plan_id)
    SELECT p.account_id, current_date - d, p.usual_minutes, sp.id
    FROM lt_piper p
    CROSS JOIN generate_series(1, 365) AS d
    JOIN session_plan sp ON sp.account_id = p.account_id AND sp.rotation_order = 1 + d % 3
    WHERE pg_temp.lt_hash(('night:' || p.n || ':' || d)) % 5 <> 0
    ORDER BY p.account_id, d DESC;

    -- 4 to 8 items a night; on half the nights the first is a fixed set.
    INSERT INTO played_item (practice_session_id, position, fixed_set_id)
    SELECT s.id, i,
           CASE WHEN i = 0 AND pg_temp.lt_hash(('set:' || s.id)) % 2 = 0 THEN fs.id END
    FROM practice_session s
    JOIN lt_piper p ON p.account_id = s.account_id
    JOIN lt_set fs ON fs.account_id = s.account_id AND fs.set_no = 1 + pg_temp.lt_hash(('which:' || s.id)) % 3
    CROSS JOIN LATERAL generate_series(0, 3 + pg_temp.lt_hash(('items:' || s.id)) % 5) AS i
    ORDER BY s.id, i;

    CREATE TEMP TABLE lt_item ON COMMIT DROP AS
    SELECT pi.id, pi.fixed_set_id, s.account_id, p.tune_count, pg_temp.lt_hash(('item:' || pi.id)) AS h
    FROM played_item pi
    JOIN practice_session s ON s.id = pi.practice_session_id
    JOIN lt_piper p ON p.account_id = s.account_id;

    -- A fixed set's tunes, in order.
    INSERT INTO played_tune (played_item_id, position, tune_id, played)
    SELECT i.id, f.position, f.tune_id, pg_temp.lt_hash(('played:' || i.id || ':' || f.position)) % 20 <> 0
    FROM lt_item i
    JOIN fixed_set_tune f ON f.fixed_set_id = i.fixed_set_id;

    -- Otherwise 1 to 3 tunes of one type (a piobaireachd alone), starting from a tune picked by hash.
    INSERT INTO played_tune (played_item_id, position, tune_id, played)
    SELECT i.id, j, t.id, pg_temp.lt_hash(('played:' || i.id || ':' || j)) % 20 <> 0
    FROM lt_item i
    JOIN lt_tune lead ON lead.account_id = i.account_id AND lead.k = i.h % i.tune_count
    CROSS JOIN LATERAL generate_series(0,
            LEAST(CASE WHEN lead.type = 'PIOBAIREACHD' THEN 1 ELSE 1 + (i.h / 7) % 3 END, lead.nt) - 1) AS j
    JOIN lt_tune t ON t.account_id = i.account_id AND t.type = lead.type AND t.kt = (lead.kt + j) % lead.nt
    WHERE i.fixed_set_id IS NULL;

    SELECT count(*) INTO sessions FROM practice_session s JOIN lt_piper p ON p.account_id = s.account_id;
    SELECT count(*) INTO tunes_played FROM played_tune pt JOIN lt_item i ON i.id = pt.played_item_id;
    RETURN format('%s load-test pipers: %s tunes, %s sessions, %s tunes in the log', pipers,
            (SELECT count(*) FROM lt_tune), sessions, tunes_played);
END
$seed$;
