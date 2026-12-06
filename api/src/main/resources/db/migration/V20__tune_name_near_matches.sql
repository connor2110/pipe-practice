-- Near matches in the tune-name catalogue (builder note 29): the assistant looks a piper's
-- spelling up ("Cairnmore Feryman") and is offered the catalogue's close names ("The Cairnmore
-- Ferryman"). PostgreSQL's trigram similarity, with an index so a 12,000-name catalogue answers
-- at once. pg_trgm is a trusted extension, so the database's owner may add it.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX tune_name_trigrams ON tune_name USING gin (lower(name) gin_trgm_ops);
