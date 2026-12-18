package dev.laib.mcp.provider;

import dev.laib.mcp.exception.CourseAccessDeniedException;
import dev.laib.mcp.model.CourseScope;
import dev.laib.mcp.model.CourseTask;
import dev.laib.mcp.model.StudentAttempt;
import dev.laib.mcp.model.VisibleFeedback;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Synthetic fixtures only. No fallback from a failed database lookup. */
public final class LocalCourseAdapter implements CourseContextProvider {
    private static final Set<String> STUDENTS = Set.of("demo-a", "demo-b", "demo-new");
    private static final Map<String, StudentAttempt> ATTEMPTS = Map.of(
            "demo-a", new StudentAttempt("""
                    int maximum(const int a[], int n) {
                        int best = 0;
                        for (int i = 0; i < n; ++i)
                            if (a[i] > best) best = a[i];
                        return best;
                    }
                    """),
            "demo-b", new StudentAttempt("""
                    int maximum(const int a[], int n) {
                        int best = a[0];
                        for (int i = 1; i < n - 1; ++i)
                            if (a[i] > best) best = a[i];
                        return best;
                    }
                    """));

    private final CourseScope scope;

    public LocalCourseAdapter(CourseScope scope) {
        this.scope = scope;
    }

    @Override
    public CourseTask currentTask() {
        if (!scope.taskId().equals("array-max") || !STUDENTS.contains(scope.studentId())) {
            throw new CourseAccessDeniedException();
        }
        return new CourseTask("Return the largest integer in a nonempty array of length n.", "C arrays");
    }

    @Override
    public Optional<StudentAttempt> myAttempt() {
        currentTask();
        return Optional.ofNullable(ATTEMPTS.get(scope.studentId()));
    }

    @Override
    public Optional<VisibleFeedback> visibleFeedback() {
        return myAttempt().map(ignored -> new VisibleFeedback("Wrong Answer", ""));
    }
}
