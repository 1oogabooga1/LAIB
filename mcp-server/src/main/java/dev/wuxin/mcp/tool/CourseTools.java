package dev.wuxin.mcp.tool;

import dev.wuxin.mcp.exception.CourseAccessDeniedException;
import dev.wuxin.mcp.provider.CourseContextProvider;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Configuration(proxyBeanMethods = false)
class CourseTools {
    private static final Map<String, Object> NO_ARGUMENTS = Map.of(
            "type", "object", "properties", Map.of(), "additionalProperties", false);

    @Bean
    List<SyncToolSpecification> tools(CourseContextProvider course) {
        return List.of(
                tool("get_current_task", "Read the active exercise statement and topic.",
                        () -> Map.of("task", course.currentTask())),
                tool("get_my_attempt", "Read your code for the attempt selected for this hint.",
                        () -> course.myAttempt().map(attempt -> Map.of("attempt", attempt)).orElse(Map.of())),
                tool("get_visible_feedback", "Read published feedback for the attempt selected for this hint.",
                        () -> course.visibleFeedback().map(feedback -> Map.of("feedback", feedback)).orElse(Map.of())));
    }

    private static SyncToolSpecification tool(String name, String description, Supplier<Map<String, ?>> lookup) {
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
                var response = lookup.get();
                return CallToolResult.builder().structuredContent(response)
                        .addTextContent(McpJsonDefaults.getMapper().writeValueAsString(response)).build();
            } catch (CourseAccessDeniedException | DataAccessException | IOException e) {
                // Do not distinguish missing tasks from revoked grants or expose database details.
                return error("Course context unavailable.");
            }
        });
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }
}
