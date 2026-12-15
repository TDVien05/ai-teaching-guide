-- Weekly class schedule kept by the teacher, and the link to the teacher's Google account (PROJECT.md §1, 2026-12-15).
-- Times are wall-clock times in Asia/Ho_Chi_Minh (one timezone for the whole app).
-- google_event_id: the recurring event created in the teacher's calendar; NULL = not synced.
CREATE TABLE class_schedules (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    class_id        uuid         NOT NULL REFERENCES classes (id) ON DELETE CASCADE,
    weekday         smallint     NOT NULL CHECK (weekday BETWEEN 1 AND 7),
    start_time      time         NOT NULL,
    end_time        time         NOT NULL,
    starts_on       date         NOT NULL,
    ends_on         date         NOT NULL,
    room            varchar(100),
    note            varchar(500),
    google_event_id varchar(100),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    CHECK (end_time > start_time),
    CHECK (ends_on >= starts_on)
);
CREATE INDEX ix_class_schedules_class ON class_schedules (class_id, weekday, start_time);

-- refresh_token_enc: the refresh token, encrypted with a key from the environment. Never stored in plain text.
CREATE TABLE teacher_google_links (
    teacher_id         uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    refresh_token_enc  text        NOT NULL,
    linked_at          timestamptz NOT NULL DEFAULT now()
);
