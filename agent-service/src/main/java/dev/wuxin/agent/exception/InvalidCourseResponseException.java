package dev.wuxin.agent.exception;

/** A successful tool call returned a payload outside the course contract. */
public final class InvalidCourseResponseException extends RuntimeException {
    public InvalidCourseResponseException() {
        super("Invalid course response");
    }
}
