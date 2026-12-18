package dev.wuxin.mcp.provider;

import dev.wuxin.mcp.exception.CourseAccessDeniedException;
import dev.wuxin.mcp.model.CourseScope;
import dev.wuxin.mcp.model.CourseTask;
import dev.wuxin.mcp.model.VisibleFeedback;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalCourseAdapterTest {
    @Test
    void studentsSeeTheSameTaskAndOnlyTheirOwnProgram() {
        var a = new LocalCourseAdapter(new CourseScope("demo-a", "array-max"));
        var b = new LocalCourseAdapter(new CourseScope("demo-b", "array-max"));
        assertEquals(new CourseTask("Return the largest integer in a nonempty array of length n.", "C arrays"),
                a.currentTask());
        assertEquals(a.currentTask(), b.currentTask());
        assertTrue(a.myAttempt().orElseThrow().code().contains("int best = 0"));
        assertTrue(b.myAttempt().orElseThrow().code().contains("i < n - 1"));
        assertEquals(new VisibleFeedback("Wrong Answer", ""), a.visibleFeedback().orElseThrow());
    }

    @Test
    void beginnerHasTaskAccessBeforeSubmitting() {
        var course = new LocalCourseAdapter(new CourseScope("demo-new", "array-max"));
        assertEquals("C arrays", course.currentTask().topic());
        assertTrue(course.myAttempt().isEmpty());
        assertTrue(course.visibleFeedback().isEmpty());
    }

    @Test
    void unknownStudentOrTaskDeniesAllReads() {
        assertDenied(new LocalCourseAdapter(new CourseScope("unknown", "array-max")));
        assertDenied(new LocalCourseAdapter(new CourseScope("demo-a", "other")));
    }

    @Test
    void requiresAnExplicitScope() {
        assertThrows(IllegalArgumentException.class, () -> new CourseScope("", "array-max"));
        assertThrows(IllegalArgumentException.class, () -> new CourseScope("demo-a", null));
    }

    private static void assertDenied(CourseContextProvider course) {
        assertThrows(CourseAccessDeniedException.class, course::currentTask);
        assertThrows(CourseAccessDeniedException.class, course::myAttempt);
        assertThrows(CourseAccessDeniedException.class, course::visibleFeedback);
    }
}
