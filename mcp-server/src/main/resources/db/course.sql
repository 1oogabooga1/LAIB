--liquibase formatted sql

--changeset laib:001-course-context
CREATE TABLE course_task (
    task_id text PRIMARY KEY,
    statement text NOT NULL,
    topic text NOT NULL,
    hints_enabled boolean NOT NULL DEFAULT false
);

CREATE TABLE task_access (
    student_id text NOT NULL,
    task_id text NOT NULL REFERENCES course_task (task_id),
    allowed boolean NOT NULL DEFAULT false,
    PRIMARY KEY (student_id, task_id)
);

CREATE TABLE student_attempt (
    attempt_id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    student_id text NOT NULL,
    task_id text NOT NULL,
    submitted_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    code text NOT NULL,
    visible_verdict text,
    visible_diagnostics text NOT NULL DEFAULT '',
    FOREIGN KEY (student_id, task_id) REFERENCES task_access (student_id, task_id),
    CHECK (visible_verdict IS NOT NULL OR visible_diagnostics = '')
);

CREATE INDEX student_attempt_latest ON student_attempt
    (student_id, task_id, submitted_at DESC, attempt_id DESC);

--rollback DROP TABLE student_attempt;
--rollback DROP TABLE task_access;
--rollback DROP TABLE course_task;
