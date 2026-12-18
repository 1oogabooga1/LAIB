package dev.laib.mcp;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Synthetic fixtures only. No fallback from a failed database lookup. */
record LocalCourseAdapter(CourseContextProvider.Scope scope) implements CourseContextProvider {
    private static final Set<String> STUDENTS = Set.of("demo-a", "demo-b", "demo-new");
    private static final Map<String, Attempt> ATTEMPTS = Map.of(
            "demo-a", new Attempt("""
                    int maximum(const int a[], int n) {
                        int best = 0;
                        for (int i = 0; i < n; ++i)
                            if (a[i] > best) best = a[i];
                        return best;
                    }
                    """),
            "demo-b", new Attempt("""
                    int maximum(const int a[], int n) {
                        int best = a[0];
                        for (int i = 1; i < n - 1; ++i)
                            if (a[i] > best) best = a[i];
                        return best;
                    }
                    """));

    @Override
    public Task currentTask() {
        if (!scope.taskId().equals("array-max") || !STUDENTS.contains(scope.studentId())) {
            throw new SecurityException();
        }
        return new Task("Return the largest integer in a nonempty array of length n.", "C arrays");
    }

    @Override
    public Optional<Attempt> myAttempt() {
        currentTask();
        return Optional.ofNullable(ATTEMPTS.get(scope.studentId()));
    }

    @Override
    public Optional<Feedback> visibleFeedback() {
        return myAttempt().map(ignored -> new Feedback("Wrong Answer", ""));
    }
}
