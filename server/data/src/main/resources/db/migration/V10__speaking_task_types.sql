-- More Speaking task types (docs/12-speaking-plan.md, "Task types"). Short answer, opposites, sentence build and
-- re-tell need an answer key that stays on the server until the learner has answered.
ALTER TABLE speaking_prompts DROP CONSTRAINT speaking_prompts_task_check;
ALTER TABLE speaking_prompts ADD CONSTRAINT speaking_prompts_task_check CHECK (task IN (
    'read_aloud', 'speak_topic', 'interview', 'cue_card', 'situation',
    'short_answer', 'opposite', 'sentence_build', 'retell'));
ALTER TABLE speaking_prompts ADD COLUMN answers TEXT NOT NULL DEFAULT '[]'; -- JSON array: accepted answers, model sentences or key ideas
