-- Account roles: students keep a grade, admins have none. Later roles need a new migration that widens this check.
ALTER TABLE users ADD COLUMN role varchar(20) NOT NULL DEFAULT 'STUDENT' CHECK (role IN ('STUDENT', 'ADMIN'));
ALTER TABLE users ALTER COLUMN grade DROP NOT NULL;
ALTER TABLE users ADD CONSTRAINT ck_users_student_grade CHECK (role <> 'STUDENT' OR grade IS NOT NULL);

-- Documents uploaded by admins. Original file names are never stored; the admin types the title.
CREATE TABLE library_documents (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    title           varchar(200) NOT NULL,
    grade           integer      NOT NULL CHECK (grade BETWEEN 6 AND 9),
    media_type      varchar(100) NOT NULL,
    size_bytes      bigint       NOT NULL,
    page_count      integer      NOT NULL,
    storage_key     varchar(36)  NOT NULL UNIQUE,
    uploaded_by     uuid         REFERENCES users (id) ON DELETE SET NULL,
    created_at      timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_library_documents_created ON library_documents (created_at DESC);
