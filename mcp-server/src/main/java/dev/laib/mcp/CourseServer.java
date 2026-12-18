package dev.laib.mcp;

import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

public final class CourseServer {
    private static final Map<String, Object> NO_ARGUMENTS = Map.of(
            "type", "object", "properties", Map.of(), "additionalProperties", false);

    public static void main(String[] args) {
        var scope = new CourseContextProvider.Scope(System.getenv("LAIB_STUDENT_ID"), System.getenv("LAIB_TASK_ID"));
        CourseContextProvider course = switch (System.getenv("LAIB_SOURCE")) {
            case "demo" -> new LocalCourseAdapter(scope);
            case "postgres" -> new PostgresCourseAdapter(CourseDatabase.fromEnvironment(), scope);
            case null, default -> throw new IllegalArgumentException("Set LAIB_SOURCE to demo or postgres");
        };

        // The SDK owns the stdio loop. Nothing else may write to stdout.
        McpServer.sync(new StdioServerTransportProvider(McpJsonDefaults.getMapper()))
                .serverInfo("laib-course", "0.1.0")
                .capabilities(ServerCapabilities.builder().tools(false).build())
                .tools(tools(course))
                .build();
    }

    static List<SyncToolSpecification> tools(CourseContextProvider course) {
        return List.of(
                tool("get_current_task", "Read the active exercise statement and topic.",
                        () -> Map.of("task", course.currentTask())),
                tool("get_my_attempt", "Read your latest attempt for this exercise.",
                        () -> course.myAttempt().map(attempt -> Map.of("attempt", attempt)).orElse(Map.of())),
                tool("get_visible_feedback", "Read published feedback for your latest attempt.",
                        () -> course.visibleFeedback().map(feedback -> Map.of("feedback", feedback)).orElse(Map.of())));
    }

    @FunctionalInterface
    private interface Lookup {
        Map<String, ?> read() throws SQLException;
    }

    private static SyncToolSpecification tool(String name, String description, Lookup lookup) {
        var tool = Tool.builder(name, NO_ARGUMENTS)
                .description(description)
                .annotations(ToolAnnotations.builder().readOnlyHint(true).destructiveHint(false)
                        .idempotentHint(true).openWorldHint(false).build())
                .build();
        return new SyncToolSpecification(tool, (exchange, request) -> {
            if (request.arguments() != null && !request.arguments().isEmpty()) {
                return error("This tool takes no arguments.");
            }
            try {
                var response = lookup.read();
                return CallToolResult.builder().structuredContent(response)
                        .addTextContent(McpJsonDefaults.getMapper().writeValueAsString(response)).build();
            } catch (SecurityException | SQLException | IOException e) {
                // Do not distinguish missing tasks from revoked grants or expose database details.
                return error("Course context unavailable.");
            }
        });
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }
}
