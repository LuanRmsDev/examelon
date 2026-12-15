-- A picture a recording is about (TOEIC Part 1, and later tasks that describe an image): the object key in the bucket and its alt text.
-- Both are null for a recording with no picture. The file itself lives in R2 under listening/images/.
ALTER TABLE listening_passages ADD COLUMN image_key VARCHAR(200);
ALTER TABLE listening_passages ADD COLUMN image_alt VARCHAR(300);
