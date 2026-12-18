package dev.laib.mcp;

import java.sql.SQLException;
import java.util.Optional;

/** A single student and exercise, selected by the trusted host before MCP starts. */
interface CourseContextProvider {
    record Scope(String studentId, String taskId) {
        public Scope {
            if (studentId == null || studentId.isBlank() || taskId == null || taskId.isBlank()) {
                throw new IllegalArgumentException("Student and task are required");
            }
        }
    }

    record Task(String statement, String topic) {}
    record Attempt(String code) {}
    record Feedback(String verdict, String diagnostics) {}

    Task currentTask() throws SQLException;

    /** Empty means authorized, but no attempt yet. Denied access must fail separately. */
    Optional<Attempt> myAttempt() throws SQLException;

    Optional<Feedback> visibleFeedback() throws SQLException;
}
