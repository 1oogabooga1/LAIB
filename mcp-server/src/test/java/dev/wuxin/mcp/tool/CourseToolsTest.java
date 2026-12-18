package dev.wuxin.mcp.tool;

import dev.wuxin.mcp.model.CourseScope;
import dev.wuxin.mcp.provider.CourseContextProvider;
import dev.wuxin.mcp.provider.LocalCourseAdapter;
import dev.wuxin.mcp.provider.PostgresCourseAdapter;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CourseToolsTest {
    private final CourseTools configuration = new CourseTools();
    private final CourseScope scope = new CourseScope("demo-a", "array-max");

    @Test
    void exposesOnlyReadOnlyToolsAndRejectsOverrides() {
        var tools = configuration.tools(new LocalCourseAdapter(scope));
        assertEquals(3, tools.size());
        assertEquals(Set.of("get_current_task", "get_my_attempt", "get_visible_feedback"),
                tools.stream().map(spec -> spec.tool().name()).collect(Collectors.toSet()));
        for (var spec : tools) {
            assertTrue(spec.tool().annotations().readOnlyHint());
            assertFalse(spec.tool().annotations().destructiveHint());
            assertEquals(Map.of("type", "object", "properties", Map.of(), "additionalProperties", false),
                    spec.tool().inputSchema());
            for (String key : Set.of("studentId", "taskId", "attemptId", "unexpected")) {
                var request = CallToolRequest.builder(spec.tool().name()).arguments(Map.of(key, "demo-b")).build();
                var result = spec.callHandler().apply(null, request);
                assertTrue(result.isError());
                assertNull(result.structuredContent());
            }
        }
    }

    @Test
    void textAndStructuredJsonContainOnlyTheDocumentedFields() throws IOException {
        var course = new LocalCourseAdapter(scope);
        var expected = Map.of(
                "get_current_task", Map.of("task", Map.of("statement", course.currentTask().statement(),
                        "topic", "C arrays")),
                "get_my_attempt", Map.of("attempt", Map.of("code", course.myAttempt().orElseThrow().code())),
                "get_visible_feedback", Map.of("feedback", Map.of("verdict", "Wrong Answer", "diagnostics", "")));
        var mapper = McpJsonDefaults.getMapper();
        for (var spec : configuration.tools(course)) {
            var name = spec.tool().name();
            var result = spec.callHandler().apply(null, CallToolRequest.builder(name).build());
            assertEquals(expected.get(name), mapper.convertValue(result.structuredContent(), Map.class));
            assertEquals(1, result.content().size());
            var text = (TextContent) result.content().getFirst();
            assertEquals(expected.get(name), mapper.readValue(text.text(), Map.class));
        }
    }

    @Test
    void unknownStudentCannotReadAnyContext() {
        assertUnavailable(new LocalCourseAdapter(new CourseScope("unknown", "array-max")));
    }

    @Test
    void databaseFailureDoesNotLeakDetailsOrFallBackToDemoData() {
        var unavailable = new PGSimpleDataSource() {
            @Override
            public Connection getConnection() throws SQLException {
                throw new SQLException("private database details");
            }
        };
        var course = new PostgresCourseAdapter(JdbcClient.create(unavailable), scope);
        var failure = assertThrows(DataAccessException.class, course::myAttempt);
        assertEquals("private database details", failure.getMostSpecificCause().getMessage());
        assertUnavailable(course);
    }

    private void assertUnavailable(CourseContextProvider course) {
        for (var spec : configuration.tools(course)) {
            var result = spec.callHandler().apply(null, CallToolRequest.builder(spec.tool().name()).build());
            assertTrue(result.isError());
            assertNull(result.structuredContent());
            assertEquals(1, result.content().size());
            assertEquals("Course context unavailable.", ((TextContent) result.content().getFirst()).text());
            assertFalse(result.content().toString().contains("private database details"));
        }
    }
}
