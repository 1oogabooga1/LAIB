package dev.wuxin.mcp.exception;

/** The scope is unauthorized or the selected attempt is no longer accessible. */
public final class CourseAccessDeniedException extends RuntimeException {
    public CourseAccessDeniedException() {
        super("Course access denied");
    }
}
