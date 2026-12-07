-- My World — M4 Media Metadata & Curated Expressions

ALTER TABLE media_objects
    ADD COLUMN file_name VARCHAR(255),
    ADD COLUMN duration_ms BIGINT,
    ADD COLUMN s3_upload_id VARCHAR(255);

CREATE INDEX idx_media_objects_couple ON media_objects (couple_id, created_at DESC);
