package dev.wuxin.mcp.provider;

import dev.wuxin.mcp.config.CourseDatabase;
import dev.wuxin.mcp.exception.CourseAccessDeniedException;
import dev.wuxin.mcp.model.CourseScope;
import dev.wuxin.mcp.model.VisibleFeedback;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIf;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIf(value = "databaseConfigured", disabledReason = "Set WUXIN_TEST_DB_URL or use -Dwuxin.testcontainers=true")
class PostgresCourseAdapterTest {
    private static final String TEST_URL = System.getenv("WUXIN_TEST_DB_URL");

    private final PGSimpleDataSource writer = new PGSimpleDataSource();
    private final PGSimpleDataSource reader = new PGSimpleDataSource();
    private PostgreSQLContainer postgres;
    private JdbcClient sql;
    private String schema;
    private LocalDate submissionDate;

    static boolean databaseConfigured() {
        return (TEST_URL != null && !TEST_URL.isBlank()) || Boolean.getBoolean("wuxin.testcontainers");
    }

    @BeforeAll
    void connect() {
        if (TEST_URL != null && !TEST_URL.isBlank()) {
            writer.setURL(TEST_URL);
            writer.setUser(System.getenv("WUXIN_TEST_DB_USER"));
            writer.setPassword(System.getenv("WUXIN_TEST_DB_PASSWORD"));
        } else {
            postgres = new PostgreSQLContainer("postgres:17-alpine");
            postgres.start();
            writer.setURL(postgres.getJdbcUrl());
            writer.setUser(postgres.getUsername());
            writer.setPassword(postgres.getPassword());
        }
        reader.setURL(writer.getURL());
        reader.setUser(writer.getUser());
        reader.setPassword(writer.getPassword());
        reader.setReadOnlyMode("always");
        reader.setReadOnly(true);
        sql = JdbcClient.create(writer);
    }

    @AfterAll
    void stopContainer() {
        if (postgres != null) {
            postgres.close();
        }
    }

    @BeforeEach
    void createCourse() throws Exception {
        String name = "wuxin_test_" + UUID.randomUUID().toString().replace("-", "");
        sql.sql("CREATE SCHEMA " + name).update();
        schema = name;
        submissionDate = LocalDate.of(2026, 1, 1);
        writer.setCurrentSchema(schema);
        reader.setCurrentSchema(schema);
        CourseDatabase.migrate(writer);
        sql.sql("""
                INSERT INTO course_task VALUES ('max', 'Find maximum', 'arrays', true),
                                               ('min', 'Find minimum', 'arrays', true)
                """).update();
        sql.sql("""
                INSERT INTO task_access VALUES ('a', 'max', true), ('a', 'min', true),
                                               ('b', 'max', true), ('c', 'max', true)
                """).update();
    }

    @AfterEach
    void dropCourse() {
        if (schema != null) {
            sql.sql("DROP SCHEMA " + schema + " CASCADE").update();
            schema = null;
        }
    }

    @Test
    void migrationCanRunAgainWithoutRecreatingTables() throws Exception {
        CourseDatabase.migrate(writer);
        assertEquals("Find maximum", course("a", "max").currentTask().statement());
        assertEquals(1, sql.sql("SELECT count(*) FROM databasechangelog WHERE id='001-course-context'")
                .query(Integer.class).single());
    }

    @Test
    void isolatesStudentsAndTasksAndBreaksTimestampTiesById() {
        sql.sql("""
                INSERT INTO student_attempt
                    (student_id, task_id, code, submitted_at, visible_verdict, visible_diagnostics)
                VALUES ('a', 'max', 'old', '2026-01-01', 'Wrong Answer', 'previous'),
                       ('a', 'max', 'new', '2026-01-01', NULL, ''),
                       ('a', 'min', 'different task', '2026-01-02', 'OK', ''),
                       ('b', 'max', 'different student', '2026-01-03', 'OK', 'private')
                """).update();
        var a = course("a", "max");
        assertEquals("Find maximum", a.currentTask().statement());
        assertEquals("new", a.myAttempt().orElseThrow().code());
        assertTrue(a.visibleFeedback().isEmpty());
        publish("new");
        assertEquals(new VisibleFeedback("OK", "passed"), a.visibleFeedback().orElseThrow());
        assertEquals("different task", course("a", "min").myAttempt().orElseThrow().code());
        var b = course("b", "max");
        assertEquals("different student", b.myAttempt().orElseThrow().code());
        assertEquals("private", b.visibleFeedback().orElseThrow().diagnostics());
        assertDenied(course("b", "min"));
        assertDenied(course("unknown", "max"));
        assertDenied(course("a", "unknown"));
    }

    @Test
    void newerSubmissionOnlyAffectsTheNextHint() {
        submit("A", "first");
        var hint = course("a", "max");
        assertEquals("A", hint.myAttempt().orElseThrow().code());
        submit("B", "second");
        assertEquals("first", hint.visibleFeedback().orElseThrow().diagnostics());
        assertSelection(hint, "A", "first");
        assertSelection(course("a", "max"), "B", "second");
    }

    @Test
    void feedbackCanSelectTheAttemptBeforeCodeIsRead() {
        submit("A", "first");
        var hint = course("a", "max");
        assertEquals("first", hint.visibleFeedback().orElseThrow().diagnostics());
        submit("B", "second");
        assertSelection(hint, "A", "first");
    }

    @Test
    void pendingFeedbackStaysWithTheSelectedAttemptAndCanBePublishedLater() {
        submit("A", null);
        var hint = course("a", "max");
        assertTrue(hint.visibleFeedback().isEmpty());
        submit("B", "second");
        assertTrue(hint.visibleFeedback().isEmpty());
        publish("A");
        assertSelection(hint, "A", "passed");
    }

    @Test
    void noSubmissionIsAlsoPinnedButReadingTheTaskAloneDoesNotPin() {
        var hint = course("a", "max");
        var feedbackFirst = course("a", "max");
        var other = course("a", "max");
        assertEquals("Find maximum", other.currentTask().statement());
        assertTrue(hint.myAttempt().isEmpty());
        assertTrue(feedbackFirst.visibleFeedback().isEmpty());
        submit("A", "first");
        assertTrue(feedbackFirst.myAttempt().isEmpty());
        assertTrue(hint.visibleFeedback().isEmpty());
        assertTrue(hint.myAttempt().isEmpty());
        assertSelection(other, "A", "first");
        assertSelection(course("a", "max"), "A", "first");
    }

    @Test
    void revocationStopsAnExistingHintWithoutAffectingOtherStudents() {
        submit("A", "first");
        var hint = course("a", "max");
        assertSelection(hint, "A", "first");
        sql.sql("""
                INSERT INTO student_attempt (student_id, task_id, code)
                VALUES ('b', 'max', 'different student')
                """).update();
        sql.sql("UPDATE task_access SET allowed=false WHERE student_id='a'").update();
        assertDenied(hint);
        assertEquals("different student", course("b", "max").myAttempt().orElseThrow().code());
    }

    @Test
    void aDeniedReadCannotPinAnEmptySelection() {
        var hint = course("a", "max");
        sql.sql("UPDATE task_access SET allowed=false WHERE student_id='a'").update();
        assertDenied(hint);
        submit("A", "first");
        sql.sql("UPDATE task_access SET allowed=true WHERE student_id='a'").update();
        assertSelection(hint, "A", "first");
    }

    @Test
    void disablingHintsBlocksSelectedAndEmptyContexts() {
        submit("A", "first");
        var hint = course("a", "max");
        var beginner = course("c", "max");
        assertSelection(hint, "A", "first");
        assertTrue(beginner.myAttempt().isEmpty());
        assertTrue(beginner.visibleFeedback().isEmpty());
        sql.sql("UPDATE course_task SET hints_enabled=false WHERE task_id='max'").update();
        assertDenied(hint);
        assertDenied(beginner);
    }

    @Test
    void deletedSelectionCannotBeReplacedByAnotherAttempt() {
        submit("A", "first");
        var hint = course("a", "max");
        assertSelection(hint, "A", "first");
        submit("B", "second");
        sql.sql("DELETE FROM student_attempt WHERE code='A'").update();
        assertAttemptInaccessible(hint);
        assertSelection(course("a", "max"), "B", "second");
    }

    @Test
    void pinnedIdCannotBypassStudentOrTaskScope() {
        submit("A", "first");
        var hint = course("a", "max");
        assertSelection(hint, "A", "first");
        sql.sql("UPDATE student_attempt SET student_id='b' WHERE code='A'").update();
        assertAttemptInaccessible(hint);
        sql.sql("UPDATE student_attempt SET student_id='a', task_id='min' WHERE code='A'").update();
        assertAttemptInaccessible(hint);
    }

    @Test
    void concurrentFirstReadsAgreeEvenWhenASubmissionRacesThem() throws Exception {
        submit("A", "first");
        var hint = course("a", "max");
        var start = new CyclicBarrier(3);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var code = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return hint.myAttempt().orElseThrow().code();
            });
            var feedback = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return hint.visibleFeedback().orElseThrow().diagnostics();
            });
            start.await(5, TimeUnit.SECONDS);
            submit("B", "second");
            String selected = code.get(10, TimeUnit.SECONDS);
            assertTrue(selected.equals("A") || selected.equals("B"));
            String expected = selected.equals("A") ? "first" : "second";
            assertEquals(expected, feedback.get(10, TimeUnit.SECONDS));
            assertSelection(hint, selected, expected);
        }
    }

    private CourseContextProvider course(String student, String task) {
        return new PostgresCourseAdapter(JdbcClient.create(reader), new CourseScope(student, task));
    }

    private void submit(String code, String diagnostics) {
        sql.sql("""
                INSERT INTO student_attempt
                    (student_id, task_id, code, submitted_at, visible_verdict, visible_diagnostics)
                VALUES ('a', 'max', :code, :submittedAt, :verdict, :diagnostics)
                """)
                .param("code", code)
                .param("submittedAt", submissionDate)
                .param("verdict", diagnostics == null ? null : "OK")
                .param("diagnostics", diagnostics == null ? "" : diagnostics)
                .update();
        submissionDate = submissionDate.plusDays(1);
    }

    private void publish(String code) {
        sql.sql("UPDATE student_attempt SET visible_verdict='OK', visible_diagnostics='passed' WHERE code=:code")
                .param("code", code).update();
    }

    private static void assertSelection(CourseContextProvider course, String code, String diagnostics) {
        assertEquals(code, course.myAttempt().orElseThrow().code());
        assertEquals(new VisibleFeedback("OK", diagnostics), course.visibleFeedback().orElseThrow());
    }

    private static void assertDenied(CourseContextProvider course) {
        assertThrows(CourseAccessDeniedException.class, course::currentTask);
        assertAttemptInaccessible(course);
    }

    private static void assertAttemptInaccessible(CourseContextProvider course) {
        assertThrows(CourseAccessDeniedException.class, course::myAttempt);
        assertThrows(CourseAccessDeniedException.class, course::visibleFeedback);
    }
}
