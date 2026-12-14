-- Listening & writing and Reading & writing are exercise skills too.
ALTER TABLE exercise_sets DROP CONSTRAINT exercise_sets_skill_check;
ALTER TABLE exercise_sets ADD CONSTRAINT exercise_sets_skill_check CHECK (skill IN ('grammar', 'vocabulary', 'reading', 'writing', 'listen_write', 'read_write'));
