package dev.laib.mcp;

import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@SpringBootApplication(proxyBeanMethods = false)
public class CourseServer {
    private static final Map<String, Object> NO_ARGUMENTS = Map.of(
            "type", "object", "properties", Map.of(), "additionalProperties", false);

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && "--migrate".equals(args[0])) {
            CourseDatabase.migrate(CourseDatabase.fromEnvironment());
            return;
        }
        // The agent can launch this process from a directory with its own application.properties.
        var app = new SpringApplication(CourseServer.class);
        app.setDefaultProperties(Map.of("spring.config.location", "classpath:/laib/application.properties"));
        app.run(args);
    }

    @Bean
    CourseContextProvider courseContext() {
        // Treat IDs literally, without Spring property placeholder expansion.
        var scope = new CourseContextProvider.Scope(
                System.getenv("LAIB_STUDENT_ID"), System.getenv("LAIB_TASK_ID"));
        return switch (System.getenv("LAIB_SOURCE")) {
            case "demo" -> new LocalCourseAdapter(scope);
            case "postgres" -> {
                var db = CourseDatabase.fromEnvironment();
                db.setReadOnly(true);
                yield new PostgresCourseAdapter(JdbcClient.create(db), scope);
            }
            case null, default -> throw new IllegalArgumentException("Set LAIB_SOURCE to demo or postgres");
        };
    }

    @Bean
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
        Map<String, ?> read();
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
            } catch (SecurityException | DataAccessException | IOException e) {
                // Do not distinguish missing tasks from revoked grants or expose database details.
                return error("Course context unavailable.");
            }
        });
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }
}
