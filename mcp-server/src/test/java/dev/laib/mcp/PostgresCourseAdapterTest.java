package dev.laib.mcp;

import dev.laib.mcp.CourseContextProvider.Scope;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PostgresCourseAdapterTest {
    @Test
    void checksAccessOnEveryReadAndKeepsFeedbackWithTheLatestAttempt() throws Exception {
        var db = new PGSimpleDataSource();
        String url = System.getenv("LAIB_TEST_DB_URL");
        if (url != null && !url.isBlank()) {
            db.setURL(url);
            db.setUser(System.getenv("LAIB_TEST_DB_USER"));
            db.setPassword(System.getenv("LAIB_TEST_DB_PASSWORD"));
            verifyAccess(db);
            return;
        }

        assumeTrue(Boolean.getBoolean("laib.testcontainers"),
                "Set LAIB_TEST_DB_URL or run with -Dlaib.testcontainers=true");
        try (var postgres = new PostgreSQLContainer("postgres:17-alpine")) {
            postgres.start();
            db.setURL(postgres.getJdbcUrl());
            db.setUser(postgres.getUsername());
            db.setPassword(postgres.getPassword());
            verifyAccess(db);
        }
    }

    private static void verifyAccess(PGSimpleDataSource db) throws Exception {
        String schema = "laib_test_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = db.getConnection(); var sql = connection.createStatement()) {
            sql.execute("CREATE SCHEMA " + schema);
            try {
                db.setCurrentSchema(schema);
                sql.execute("SET search_path TO " + schema);
                CourseDatabase.migrate(db);
                CourseDatabase.migrate(db);

                sql.execute("""
                        INSERT INTO course_task VALUES ('max', 'Find maximum', 'arrays', true),
                                                       ('min', 'Find minimum', 'arrays', true);
                        INSERT INTO task_access VALUES ('a', 'max', true), ('a', 'min', true),
                                                       ('b', 'max', true), ('c', 'max', true);
                        INSERT INTO student_attempt
                            (student_id, task_id, code, submitted_at, visible_verdict, visible_diagnostics)
                        VALUES ('a', 'max', 'old', '2026-01-01', 'Wrong Answer', 'previous'),
                               ('a', 'max', 'new', '2026-01-01', NULL, ''),
                               ('a', 'min', 'different task', '2026-01-02', 'OK', ''),
                               ('b', 'max', 'different student', '2026-01-03', 'OK', 'private')
                        """);
                db.setReadOnlyMode("always");
                db.setReadOnly(true);
                var jdbc = JdbcClient.create(db);
                var a = new PostgresCourseAdapter(jdbc, new Scope("a", "max"));
                assertEquals("Find maximum", a.currentTask().statement());
                assertEquals("new", a.myAttempt().orElseThrow().code());
                assertTrue(a.visibleFeedback().isEmpty());

                sql.execute("UPDATE student_attempt SET visible_verdict='OK', visible_diagnostics='passed' WHERE code='new'");
                assertEquals(new CourseContextProvider.Feedback("OK", "passed"), a.visibleFeedback().orElseThrow());
                var c = new PostgresCourseAdapter(jdbc, new Scope("c", "max"));
                assertTrue(c.myAttempt().isEmpty());
                assertTrue(c.visibleFeedback().isEmpty());
                assertDenied(new PostgresCourseAdapter(jdbc, new Scope("b", "min")));

                sql.execute("UPDATE task_access SET allowed=false WHERE student_id='a'");
                assertDenied(a);
                assertEquals("different student", new PostgresCourseAdapter(jdbc, new Scope("b", "max"))
                        .myAttempt().orElseThrow().code());
                sql.execute("UPDATE course_task SET hints_enabled=false WHERE task_id='max'");
                assertDenied(c);
            } finally {
                sql.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }

    private static void assertDenied(CourseContextProvider course) {
        assertThrows(SecurityException.class, course::currentTask);
        assertThrows(SecurityException.class, course::myAttempt);
        assertThrows(SecurityException.class, course::visibleFeedback);
    }
}
