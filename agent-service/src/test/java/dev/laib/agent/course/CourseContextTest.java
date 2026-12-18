package dev.laib.agent.course;

import dev.laib.agent.course.model.CourseTask;
import dev.laib.agent.course.model.StudentAttempt;
import dev.laib.agent.course.model.VisibleFeedback;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CourseContextTest {
    @Test
    void canRepresentAnUngradedSubmissionWithoutAnyTransport() {
        CourseContext course = new CourseContext() {
            @Override
            public CourseTask currentTask() {
                return new CourseTask("Find the maximum", "arrays");
            }

            @Override
            public Optional<StudentAttempt> myAttempt() {
                return Optional.of(new StudentAttempt("return a[0];"));
            }

            @Override
            public Optional<VisibleFeedback> visibleFeedback() {
                return Optional.empty();
            }
        };

        assertEquals("arrays", course.currentTask().topic());
        assertEquals("return a[0];", course.myAttempt().orElseThrow().code());
        assertTrue(course.visibleFeedback().isEmpty());
    }
}
