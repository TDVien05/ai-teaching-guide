-- Ingest tệp đính kèm (ảnh/PDF, kể cả PDF scan và PDF có hình vẽ) vào PostgreSQL:
--   attachment_pages : nội dung từng trang (text layer / chép bằng vision) + mô tả hình
--   content_chunks   : đoạn nhỏ để truy hồi, có full-text index (tsvector) và embedding (pgvector)
-- Yêu cầu image pgvector/pgvector:*-pg17 (có extension vector và unaccent).

CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS unaccent;

-- PostgreSQL chưa có từ điển tiếng Việt: 'simple' + unaccent để "phuong trinh" khớp "phương trình".
-- unaccent() không IMMUTABLE nên bọc lại với dictionary cố định để dùng trong generated column.
CREATE OR REPLACE FUNCTION f_unaccent(text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
AS $$ SELECT public.unaccent('public.unaccent'::regdictionary, $1) $$;

-- ---------------------------------------------------------------- attachments
ALTER TABLE attachments
    ADD COLUMN extraction_status varchar(30) NOT NULL DEFAULT 'PENDING'
        CHECK (extraction_status IN ('PENDING', 'PROCESSING', 'DONE', 'NEEDS_MANUAL_INPUT', 'FAILED')),
    ADD COLUMN file_deleted_at timestamptz,
    ADD COLUMN updated_at timestamptz NOT NULL DEFAULT now(),
    ALTER COLUMN extraction_warning TYPE varchar(2000);

CREATE INDEX ix_attachments_extraction_queue ON attachments (extraction_status, updated_at)
    WHERE extraction_status IN ('PENDING', 'PROCESSING');

-- ---------------------------------------------------------------- attachment_pages
CREATE TABLE attachment_pages (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    attachment_id       uuid          NOT NULL REFERENCES attachments (id) ON DELETE CASCADE,
    page_number         integer       NOT NULL CHECK (page_number >= 1),
    -- TEXT: chỉ chữ; SCANNED: ảnh chụp/scan, chữ phải đọc bằng vision; MIXED: chữ + hình vẽ/sơ đồ;
    -- IMAGE: tệp ảnh; EMPTY: trang trắng
    kind                varchar(20)   NOT NULL CHECK (kind IN ('TEXT', 'SCANNED', 'MIXED', 'IMAGE', 'EMPTY')),
    text                text          NOT NULL DEFAULT '',
    text_method         varchar(20)   NOT NULL CHECK (text_method IN ('TEXT_LAYER', 'VISION', 'NONE')),
    figure_description  text,
    image_count         integer       NOT NULL DEFAULT 0,
    image_coverage      numeric(5, 4) NOT NULL DEFAULT 0,
    created_at          timestamptz   NOT NULL DEFAULT now(),
    UNIQUE (attachment_id, page_number)
);

-- ---------------------------------------------------------------- content_chunks
CREATE TABLE content_chunks (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id              uuid          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    assignment_id        uuid          NOT NULL REFERENCES assignments (id) ON DELETE CASCADE,
    attachment_id        uuid          REFERENCES attachments (id) ON DELETE CASCADE,
    source               varchar(20)   NOT NULL CHECK (source IN ('PROMPT', 'ATTACHMENT')),
    page_number          integer,
    chunk_index          integer       NOT NULL CHECK (chunk_index >= 0),
    content_type         varchar(20)   NOT NULL CHECK (content_type IN ('TEXT', 'FIGURE')),
    content              text          NOT NULL,
    char_count           integer       NOT NULL,
    -- Số chiều tuỳ model embedding; HNSW index theo từng số chiều được backend tạo lúc chạy
    -- (xem ContentChunkStore.ensureVectorIndex).
    embedding            vector,
    embedding_model      varchar(120),
    embedding_dimensions integer,
    embedded_at          timestamptz,
    created_at           timestamptz   NOT NULL DEFAULT now(),
    search_vector        tsvector GENERATED ALWAYS AS (to_tsvector('simple', f_unaccent(content))) STORED,
    CHECK ((embedding IS NULL) = (embedding_model IS NULL))
);
CREATE INDEX ix_content_chunks_user ON content_chunks (user_id);
CREATE INDEX ix_content_chunks_assignment ON content_chunks (assignment_id, source);
CREATE INDEX ix_content_chunks_attachment ON content_chunks (attachment_id);
CREATE INDEX ix_content_chunks_search ON content_chunks USING gin (search_vector);
CREATE INDEX ix_content_chunks_embedding_backlog ON content_chunks (created_at) WHERE embedding IS NULL;

-- ---------------------------------------------------------------- llm_usage
ALTER TABLE llm_usage DROP CONSTRAINT llm_usage_task_check;
ALTER TABLE llm_usage ADD CONSTRAINT llm_usage_task_check
    CHECK (task IN ('ROADMAP', 'GUIDE_STEP', 'EXTRACTION', 'EMBEDDING'));
