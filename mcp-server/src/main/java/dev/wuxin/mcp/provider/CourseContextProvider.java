package dev.wuxin.mcp.provider;

import dev.wuxin.mcp.model.CourseTask;
import dev.wuxin.mcp.model.StudentAttempt;
import dev.wuxin.mcp.model.VisibleFeedback;

import java.util.Optional;

/**
 * Authorized reads for one student, task and hint request. Check access on every read.
 * The first attempt or feedback read fixes the attempt identity (including absence)
 * for both methods. Access and storage failures must propagate as exceptions.
 */
public interface CourseContextProvider {
    CourseTask currentTask();

    /** Empty if no submission existed when the selection was made. */
    Optional<StudentAttempt> myAttempt();

    /** Empty if no attempt was selected or its feedback is still pending. */
    Optional<VisibleFeedback> visibleFeedback();
}
