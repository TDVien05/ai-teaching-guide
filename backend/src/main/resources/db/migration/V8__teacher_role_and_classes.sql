-- Adds the TEACHER role and the classes teachers run (PROJECT.md §1, 2026-12-08).
ALTER TABLE users DROP CONSTRAINT users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('STUDENT', 'ADMIN', 'TEACHER'));

-- join_password_hash: the class password is chosen by the teacher and only its hash is stored.
CREATE TABLE classes (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    teacher_id          uuid         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name                varchar(100) NOT NULL,
    join_code           varchar(8)   NOT NULL UNIQUE,
    join_password_hash  varchar(100) NOT NULL,
    created_at          timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX ix_classes_teacher ON classes (teacher_id, created_at DESC);

CREATE TABLE class_members (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    class_id    uuid        NOT NULL REFERENCES classes (id) ON DELETE CASCADE,
    student_id  uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    joined_at   timestamptz NOT NULL DEFAULT now(),
    UNIQUE (class_id, student_id)
);
CREATE INDEX ix_class_members_student ON class_members (student_id, joined_at DESC);
