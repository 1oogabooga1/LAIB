package dev.laib.mcp;

import dev.laib.mcp.CourseContextProvider.Scope;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.SQLException;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CourseServerTest {
    @Test
    void exposesOnlyReadOnlyToolsAndRejectsOverrides() {
        var tools = CourseServer.tools(new LocalCourseAdapter(new Scope("demo-a", "array-max")));
        assertEquals(Set.of("get_current_task", "get_my_attempt", "get_visible_feedback"),
                tools.stream().map(spec -> spec.tool().name()).collect(Collectors.toSet()));
        for (var spec : tools) {
            assertTrue(spec.tool().annotations().readOnlyHint());
            assertEquals(false, spec.tool().inputSchema().get("additionalProperties"));
            for (String key : Set.of("studentId", "taskId", "attemptId")) {
                var request = CallToolRequest.builder(spec.tool().name()).arguments(Map.of(key, "demo-b")).build();
                var result = spec.callHandler().apply(null, request);
                assertTrue(result.isError());
                assertNull(result.structuredContent());
            }
        }
    }

    @Test
    void unknownStudentCannotReadAnyContext() {
        var course = new LocalCourseAdapter(new Scope("unknown", "array-max"));
        for (var spec : CourseServer.tools(course)) {
            var result = spec.callHandler().apply(null, CallToolRequest.builder(spec.tool().name()).build());
            assertTrue(result.isError());
            assertNull(result.structuredContent());
        }
    }

    @Test
    void databaseFailureDoesNotLeakDetailsOrFallBackToDemoData() {
        var unavailable = new PGSimpleDataSource() {
            @Override
            public java.sql.Connection getConnection() throws SQLException {
                throw new SQLException("private database details");
            }
        };
        var course = new PostgresCourseAdapter(JdbcClient.create(unavailable), new Scope("demo-a", "array-max"));
        for (var spec : CourseServer.tools(course)) {
            var result = spec.callHandler().apply(null, CallToolRequest.builder(spec.tool().name()).build());
            assertTrue(result.isError());
            assertNull(result.structuredContent());
            assertFalse(result.content().toString().contains("private database details"));
        }
    }

    @Test
    void requiresAnExplicitScope() {
        assertThrows(IllegalArgumentException.class, () -> new Scope("", "array-max"));
        assertThrows(IllegalArgumentException.class, () -> new Scope("demo-a", null));
    }
}
