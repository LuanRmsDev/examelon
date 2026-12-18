-- The exam with the code 'det' is no longer offered (owner decision 2026-12-18): no mock test, no target exam, no content tagged
-- for it. Its own practice content lives on under neutral names in content/ (new ids, imported separately).

-- Learners. Their finished tests of that exam go, with their reviews, as do tests still open. The level snapshots taken from the
-- first such test on are removed too, so the level a learner sees goes back to the one before it; later results of other tests
-- stay in the history and count again at the learner's next test.
DELETE FROM test_reviews WHERE result_id IN (SELECT id FROM test_results WHERE exam = 'det');
DELETE FROM level_snapshots WHERE EXISTS (
    SELECT 1 FROM test_results r WHERE r.exam = 'det' AND r.user_id = level_snapshots.user_id AND level_snapshots.changed_at >= r.taken_at
);
DELETE FROM test_results WHERE exam = 'det';
DELETE FROM mock_sessions WHERE exam = 'det';
-- The learner picks another exam (or keeps "no exam") from the profile.
UPDATE learner_profiles SET target_exam = 'none' WHERE target_exam = 'det';

-- The three dictation tests become practice for PTE Academic's Write from Dictation, the same task; ids stay so attempts keep pointing at them.
UPDATE listening_tests SET exam = 'pte_academic', title = 'Write from dictation, set A' WHERE id = 'det-listening-set-1-type-a';
UPDATE listening_tests SET exam = 'pte_academic', title = 'Write from dictation, set B' WHERE id = 'det-listening-set-1-type-b';
UPDATE listening_tests SET exam = 'pte_academic', title = 'Write from dictation, sample' WHERE id = 'det-listening-sample-1';

-- The exam's own sets and recordings, replaced by the neutral copies. A set a learner has practised is retired instead of deleted.
UPDATE exercise_sets SET status = 'retired'
WHERE topic IN ('det_read_and_select', 'det_fill_in_the_blanks', 'det_read_and_complete', 'det_interactive_reading', 'det_interactive_writing');
DELETE FROM exercise_sets
WHERE topic IN ('det_read_and_select', 'det_fill_in_the_blanks', 'det_read_and_complete', 'det_interactive_reading', 'det_interactive_writing')
  AND NOT EXISTS (SELECT 1 FROM exercise_attempts a WHERE a.set_id = exercise_sets.id);
-- Recordings used by no test (these never were): their questions have no answers to keep.
DELETE FROM listening_questions WHERE passage_id IN (SELECT id FROM listening_passages WHERE task_type IN ('det_scenario', 'det_photo'))
  AND NOT EXISTS (SELECT 1 FROM listening_answers a WHERE a.question_id = listening_questions.id);
DELETE FROM listening_passages WHERE task_type IN ('det_scenario', 'det_photo')
  AND NOT EXISTS (SELECT 1 FROM listening_questions q WHERE q.passage_id = listening_passages.id);
