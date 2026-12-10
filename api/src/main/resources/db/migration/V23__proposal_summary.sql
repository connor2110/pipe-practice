-- What each proposal was, in a line ("a new plan, Test two"), written when it's made: the
-- assistant is told it on later messages, with what the piper did with it (builder note 41: the
-- history the app sends is words only, so the model thought it had never sent its proposals).
ALTER TABLE assistant_proposal ADD COLUMN summary VARCHAR(600);
