package dev.wuxin.agent.course;

import dev.wuxin.agent.course.model.CourseTask;
import dev.wuxin.agent.course.model.StudentAttempt;
import dev.wuxin.agent.course.model.VisibleFeedback;

import java.util.Optional;

/**
 * Course information for a single hint request. Code and feedback belong to the same
 * submission, whichever is read first. A failed read must abort the request.
 * The caller that opened the context owns any underlying resources.
 */
public interface CourseContext {
    CourseTask currentTask();

    /** Empty when there was no submission at selection time. */
    Optional<StudentAttempt> myAttempt();

    /** Empty when there is no selected submission or no published feedback yet. */
    Optional<VisibleFeedback> visibleFeedback();
}
