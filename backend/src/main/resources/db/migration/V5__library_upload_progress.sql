-- Admin documents are now processed in the background and their progress is stored.
-- Existing rows were fully processed before this change.
ALTER TABLE library_documents ADD COLUMN status varchar(20) NOT NULL DEFAULT 'READY'
    CHECK (status IN ('PROCESSING', 'READY', 'FAILED'));
ALTER TABLE library_documents ADD COLUMN steps_done integer NOT NULL DEFAULT 5;
ALTER TABLE library_documents ADD COLUMN current_step varchar(30);
ALTER TABLE library_documents ADD COLUMN error_code varchar(50);
ALTER TABLE library_documents ADD COLUMN error_message varchar(500);
ALTER TABLE library_documents ADD COLUMN updated_at timestamptz NOT NULL DEFAULT now();

-- A row now exists before these values are known.
ALTER TABLE library_documents ALTER COLUMN media_type DROP NOT NULL;
ALTER TABLE library_documents ALTER COLUMN page_count DROP NOT NULL;
ALTER TABLE library_documents ALTER COLUMN storage_key DROP NOT NULL;
ALTER TABLE library_documents ADD CONSTRAINT ck_library_documents_ready_file
    CHECK (status <> 'READY' OR (storage_key IS NOT NULL AND media_type IS NOT NULL AND page_count IS NOT NULL));
