package dev.wuxin.agent.exception;

/** The tool refused the read or the client could not communicate with the server. */
public final class CourseContextUnavailableException extends RuntimeException {
    public CourseContextUnavailableException() {
        super("Course context unavailable");
    }

    public CourseContextUnavailableException(Throwable cause) {
        super("Course server communication failed", cause);
    }
}
