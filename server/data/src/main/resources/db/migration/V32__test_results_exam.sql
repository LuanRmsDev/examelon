-- Which exam a mock test was for, and the score on that exam's own scale ("2.5" for TOEFL iBT). Both are null for the placement test
-- and for results saved before this column existed. Still only the outcome: no answers, texts or recordings.
ALTER TABLE test_results ADD COLUMN exam VARCHAR(32);
ALTER TABLE test_results ADD COLUMN exam_score VARCHAR(16);
