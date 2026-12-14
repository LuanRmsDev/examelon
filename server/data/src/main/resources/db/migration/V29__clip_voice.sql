-- Where a clip's voice comes from: a real person ('human') or text-to-speech ('synthetic'). The placement test uses half of each,
-- because learners hear generated voices every day and recordings of real people in the exams. Every clip so far is a real
-- recording (Mozilla Common Voice), hence the default.
ALTER TABLE clips ADD COLUMN voice VARCHAR(16) NOT NULL DEFAULT 'human';
ALTER TABLE clips ADD CONSTRAINT clips_voice_check CHECK (voice IN ('human', 'synthetic'));
