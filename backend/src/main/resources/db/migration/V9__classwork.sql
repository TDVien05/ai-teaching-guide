-- Work a teacher hands out to a class and the students' typed submissions (PROJECT.md §1, 2026-12-08).
CREATE TABLE class_assignments (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    class_id    uuid         NOT NULL REFERENCES classes (id) ON DELETE CASCADE,
    title       varchar(200) NOT NULL,
    content     text         NOT NULL,
    due_at      timestamptz,
    created_at  timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_class_assignments_class ON class_assignments (class_id, created_at DESC);

-- One row per student and assignment: submitting again replaces it.
CREATE TABLE class_submissions (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id  uuid        NOT NULL REFERENCES class_assignments (id) ON DELETE CASCADE,
    student_id     uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    content        text        NOT NULL,
    submitted_at   timestamptz NOT NULL,
    UNIQUE (assignment_id, student_id)
);
CREATE INDEX ix_class_submissions_student ON class_submissions (student_id);
