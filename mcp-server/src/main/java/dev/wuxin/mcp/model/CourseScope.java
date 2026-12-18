package dev.wuxin.mcp.model;

/** Literal identifiers supplied by the trusted host before the server starts. */
public record CourseScope(String studentId, String taskId) {
    public CourseScope {
        if (studentId == null || studentId.isBlank() || taskId == null || taskId.isBlank()) {
            throw new IllegalArgumentException("Student and task are required");
        }
    }
}
