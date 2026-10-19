-- AI Study Guide — schema khởi tạo (PROJECT.md §10)
-- Quy ước: UUID PK, timestamptz (UTC), xoá theo cascade khi user/assignment bị xoá.

CREATE TABLE users (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    username        varchar(32)  NOT NULL,
    display_name    varchar(50)  NOT NULL,
    email           varchar(254),
    password_hash   varchar(100),
    grade           integer      NOT NULL CHECK (grade BETWEEN 6 AND 9),
    status          varchar(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_users_username ON users (lower(username));
CREATE UNIQUE INDEX ux_users_email ON users (lower(email)) WHERE email IS NOT NULL;

CREATE TABLE consent_records (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    consent_type    varchar(40)  NOT NULL,
    version         varchar(20)  NOT NULL,
    verified_at     timestamptz,
    withdrawn_at    timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_consent_records_user ON consent_records (user_id);

CREATE TABLE assignments (
    id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 uuid         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    subject                 varchar(50),
    grade                   integer      NOT NULL CHECK (grade BETWEEN 6 AND 9),
    title                   varchar(120) NOT NULL,
    input_type              varchar(20)  NOT NULL CHECK (input_type IN ('TEXT', 'IMAGE', 'PDF')),
    draft_prompt_text       text,
    confirmed_prompt_text   text,
    confirmed_at            timestamptz,
    status                  varchar(30)  NOT NULL CHECK (status IN ('DRAFT', 'CONFIRMED', 'NEEDS_CLARIFICATION', 'ROADMAP_READY')),
    idempotency_key         varchar(64),
    created_at              timestamptz  NOT NULL DEFAULT now(),
    updated_at              timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_assignments_user_created ON assignments (user_id, created_at DESC);
CREATE UNIQUE INDEX ux_assignments_idempotency ON assignments (user_id, idempotency_key) WHERE idempotency_key IS NOT NULL;

CREATE TABLE attachments (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id   uuid         NOT NULL REFERENCES assignments (id) ON DELETE CASCADE,
    storage_key     varchar(200) NOT NULL UNIQUE,
    media_type      varchar(100) NOT NULL,
    size_bytes      bigint       NOT NULL CHECK (size_bytes >= 0),
    page_count      integer,
    scan_status     varchar(20)  NOT NULL CHECK (scan_status IN ('PENDING', 'CLEAN', 'REJECTED')),
    extracted_text  text,
    extraction_warning varchar(500),
    expires_at      timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_attachments_assignment ON attachments (assignment_id);
CREATE INDEX ix_attachments_expires ON attachments (expires_at) WHERE expires_at IS NOT NULL;

CREATE TABLE roadmaps (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id   uuid         NOT NULL REFERENCES assignments (id) ON DELETE CASCADE,
    schema_version  varchar(10)  NOT NULL,
    topic           varchar(200),
    learning_goal   varchar(500) NOT NULL,
    status          varchar(20)  NOT NULL CHECK (status IN ('ACTIVE', 'SUPERSEDED')),
    version         integer      NOT NULL DEFAULT 1,
    created_at      timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_roadmaps_assignment ON roadmaps (assignment_id);
CREATE UNIQUE INDEX ux_roadmaps_active ON roadmaps (assignment_id) WHERE status = 'ACTIVE';

CREATE TABLE roadmap_steps (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    roadmap_id          uuid          NOT NULL REFERENCES roadmaps (id) ON DELETE CASCADE,
    sort_order          integer       NOT NULL CHECK (sort_order >= 1),
    title               varchar(150)  NOT NULL,
    objective           varchar(500)  NOT NULL,
    student_action      varchar(1000) NOT NULL,
    guiding_question    varchar(500)  NOT NULL,
    self_check          varchar(500)  NOT NULL,
    UNIQUE (roadmap_id, sort_order)
);

CREATE TABLE step_progress (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    step_id         uuid         NOT NULL REFERENCES roadmap_steps (id) ON DELETE CASCADE,
    status          varchar(30)  NOT NULL CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED_BY_STUDENT')),
    hint_level      integer      NOT NULL DEFAULT 0 CHECK (hint_level BETWEEN 0 AND 3),
    hints_requested integer      NOT NULL DEFAULT 0 CHECK (hints_requested >= 0),
    completed_at    timestamptz,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    UNIQUE (user_id, step_id)
);
CREATE INDEX ix_step_progress_step ON step_progress (step_id);

CREATE TABLE conversations (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id   uuid         NOT NULL REFERENCES assignments (id) ON DELETE CASCADE,
    step_id         uuid         NOT NULL REFERENCES roadmap_steps (id) ON DELETE CASCADE,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    UNIQUE (step_id)
);
CREATE INDEX ix_conversations_assignment ON conversations (assignment_id);

CREATE TABLE messages (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id uuid          NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    sender          varchar(20)   NOT NULL CHECK (sender IN ('STUDENT', 'TUTOR', 'SYSTEM')),
    body            varchar(4000) NOT NULL,
    feedback_type   varchar(20)   CHECK (feedback_type IN ('QUESTION', 'HINT', 'FEEDBACK', 'CLARIFY', 'SAFETY')),
    hint_level      integer       CHECK (hint_level BETWEEN 0 AND 3),
    created_at      timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX ix_messages_conversation_created ON messages (conversation_id, created_at);

CREATE TABLE llm_usage (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid          REFERENCES users (id) ON DELETE SET NULL,
    assignment_id   uuid          REFERENCES assignments (id) ON DELETE SET NULL,
    task            varchar(20)   NOT NULL CHECK (task IN ('ROADMAP', 'GUIDE_STEP', 'EXTRACTION')),
    model           varchar(120)  NOT NULL,
    outcome         varchar(30)   NOT NULL,
    input_tokens    integer,
    output_tokens   integer,
    latency_ms      integer,
    estimated_cost  numeric(12, 6),
    created_at      timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX ix_llm_usage_user_created ON llm_usage (user_id, created_at);

CREATE TABLE safety_events (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid          REFERENCES users (id) ON DELETE SET NULL,
    assignment_id   uuid          REFERENCES assignments (id) ON DELETE SET NULL,
    event_type      varchar(40)   NOT NULL,
    created_at      timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX ix_safety_events_created ON safety_events (created_at);

-- Báo cáo của học sinh ("AI đã đưa đáp án", lỗi nội dung...). Không có trong §10, thêm cho POST /feedback.
CREATE TABLE feedback_reports (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    assignment_id   uuid          REFERENCES assignments (id) ON DELETE CASCADE,
    step_id         uuid          REFERENCES roadmap_steps (id) ON DELETE CASCADE,
    category        varchar(30)   NOT NULL CHECK (category IN ('ANSWER_LEAK', 'WRONG_CONTENT', 'SAFETY', 'BUG', 'OTHER')),
    comment         varchar(1000),
    created_at      timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX ix_feedback_reports_user ON feedback_reports (user_id, created_at);
