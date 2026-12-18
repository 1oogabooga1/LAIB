package dev.laib.mcp;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

record PostgresCourseAdapter(DataSource db, CourseContextProvider.Scope scope) implements CourseContextProvider {
    // Each read checks the grant and the instructor's current setting in the same statement.
    private static final String AUTHORIZED = """
            FROM course_task t
            JOIN task_access g ON g.task_id = t.task_id
            WHERE g.student_id = ? AND t.task_id = ? AND g.allowed AND t.hints_enabled
            """;

    @Override
    public Task currentTask() throws SQLException {
        return query("SELECT t.statement, t.topic " + AUTHORIZED,
                row -> new Task(row.getString("statement"), row.getString("topic")));
    }

    @Override
    public Optional<Attempt> myAttempt() throws SQLException {
        return query(latest("code"), row -> Optional.ofNullable(row.getString("code")).map(Attempt::new));
    }

    @Override
    public Optional<Feedback> visibleFeedback() throws SQLException {
        return query(latest("visible_verdict, visible_diagnostics"), row -> {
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

    @FunctionalInterface
    private interface RowMapper<T> {
        T read(ResultSet row) throws SQLException;
    }

    private <T> T query(String sql, RowMapper<T> mapper) throws SQLException {
        try (var connection = db.getConnection()) {
            connection.setReadOnly(true);
            try (var statement = connection.prepareStatement(sql)) {
                statement.setString(1, scope.studentId());
                statement.setString(2, scope.taskId());
                try (var row = statement.executeQuery()) {
                    if (!row.next()) {
                        throw new SecurityException();
                    }
                    return mapper.read(row);
                }
            }
        }
    }
}
