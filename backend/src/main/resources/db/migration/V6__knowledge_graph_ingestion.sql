-- Admin documents are turned into a knowledge graph after they are stored. This is a second phase with its own status,
-- so a graph failure never affects the stored file. Existing documents start as NOT_STARTED and are not ingested
-- automatically.
ALTER TABLE library_documents ADD COLUMN graph_status varchar(20) NOT NULL DEFAULT 'NOT_STARTED'
    CHECK (graph_status IN ('NOT_STARTED', 'QUEUED', 'PROCESSING', 'READY', 'FAILED'));
ALTER TABLE library_documents ADD COLUMN graph_step varchar(30);
ALTER TABLE library_documents ADD COLUMN graph_steps_done integer NOT NULL DEFAULT 0;
ALTER TABLE library_documents ADD COLUMN graph_pages_done integer NOT NULL DEFAULT 0;
ALTER TABLE library_documents ADD COLUMN graph_error_code varchar(50);
ALTER TABLE library_documents ADD COLUMN graph_error_message varchar(500);
-- Set before the first write to Neo4j: from then on, deleting the document must also delete its graph nodes.
ALTER TABLE library_documents ADD COLUMN graph_written boolean NOT NULL DEFAULT false;
ALTER TABLE library_documents ADD COLUMN graph_lesson_count integer;
ALTER TABLE library_documents ADD COLUMN graph_text_count integer;
ALTER TABLE library_documents ADD COLUMN graph_exercise_count integer;
ALTER TABLE library_documents ADD COLUMN graph_dropped_count integer;

-- Page transcriptions are saved as they are read, so an interrupted or retried job does not pay for them again.
CREATE TABLE library_pages (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id     uuid         NOT NULL REFERENCES library_documents (id) ON DELETE CASCADE,
    page_number     integer      NOT NULL,
    content         text         NOT NULL,
    model           varchar(120) NOT NULL,
    prompt_version  varchar(30)  NOT NULL,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    UNIQUE (document_id, page_number)
);

-- Knowledge graph calls are recorded separately and do not count against the daily student quota.
ALTER TABLE llm_usage DROP CONSTRAINT IF EXISTS llm_usage_task_check;
ALTER TABLE llm_usage ADD CONSTRAINT llm_usage_task_check
    CHECK (task IN ('ROADMAP', 'GUIDE_STEP', 'GENERAL_CHAT', 'EXTRACTION', 'EMBEDDING', 'KNOWLEDGE'));
