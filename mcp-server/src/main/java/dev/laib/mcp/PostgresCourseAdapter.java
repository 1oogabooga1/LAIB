package dev.laib.mcp;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Optional;

record PostgresCourseAdapter(JdbcClient jdbc, CourseContextProvider.Scope scope) implements CourseContextProvider {
    // Each read checks the grant and the instructor's current setting in the same statement.
    private static final String AUTHORIZED = """
            FROM course_task t
            JOIN task_access g ON g.task_id = t.task_id
            WHERE g.student_id = :student AND t.task_id = :task AND g.allowed AND t.hints_enabled
            """;

    @Override
    public Task currentTask() {
        return query("SELECT t.statement, t.topic " + AUTHORIZED,
                (row, index) -> new Task(row.getString("statement"), row.getString("topic")));
    }

    @Override
    public Optional<Attempt> myAttempt() {
        return query(latest("code"), (row, index) -> Optional.ofNullable(row.getString("code")).map(Attempt::new));
    }

    @Override
    public Optional<Feedback> visibleFeedback() {
        return query(latest("visible_verdict, visible_diagnostics"), (row, index) -> {
            String verdict = row.getString("visible_verdict");
            return verdict == null ? Optional.empty()
                    : Optional.of(new Feedback(verdict, row.getString("visible_diagnostics")));
        });
    }

    // Only fixed column lists from the two methods above. A missing grant returns zero rows,
    // while an authorized student with no attempts gets a single null-extended row.
    private static String latest(String columns) {
        return """
                SELECT a.* FROM (SELECT g.student_id, t.task_id %s) permitted
                LEFT JOIN LATERAL (
                    SELECT %s FROM student_attempt s
                    WHERE s.student_id = permitted.student_id AND s.task_id = permitted.task_id
                    ORDER BY submitted_at DESC, attempt_id DESC LIMIT 1
                ) a ON true
                """.formatted(AUTHORIZED, columns);
    }

    private <T> T query(String sql, RowMapper<T> mapper) {
        return jdbc.sql(sql)
                .param("student", scope.studentId())
                .param("task", scope.taskId())
                .query(mapper)
                .optional()
                .orElseThrow(SecurityException::new);
    }
}
