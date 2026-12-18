package dev.wuxin.agent.mcp;

import dev.wuxin.agent.course.CourseContext;
import dev.wuxin.agent.course.model.CourseTask;
import dev.wuxin.agent.course.model.StudentAttempt;
import dev.wuxin.agent.course.model.VisibleFeedback;
import dev.wuxin.agent.exception.CourseContextUnavailableException;
import dev.wuxin.agent.exception.InvalidCourseResponseException;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Owns one initialized STDIO client for one hint. Closing and calls are serialized
 * so the SDK cannot reinitialize a closed client with a new attempt selection.
 */
public final class McpClientAdapter implements CourseContext, AutoCloseable {
    private final McpSyncClient client;
    private boolean closed;

    McpClientAdapter(McpSyncClient client) {
        this.client = client;
    }

    @Override
    public CourseTask currentTask() {
        var task = read("get_current_task", "task", Set.of("statement", "topic"))
                .orElseThrow(InvalidCourseResponseException::new);
        return new CourseTask((String) task.get("statement"), (String) task.get("topic"));
    }

    @Override
    public Optional<StudentAttempt> myAttempt() {
        return read("get_my_attempt", "attempt", Set.of("code"))
                .map(attempt -> new StudentAttempt((String) attempt.get("code")));
    }

    @Override
    public Optional<VisibleFeedback> visibleFeedback() {
        return read("get_visible_feedback", "feedback", Set.of("verdict", "diagnostics"))
                .map(feedback -> new VisibleFeedback((String) feedback.get("verdict"),
                        (String) feedback.get("diagnostics")));
    }

    private synchronized Optional<Map<?, ?>> read(String tool, String field, Set<String> keys) {
        if (closed) {
            throw new IllegalStateException("Course client is closed");
        }
        CallToolResult result;
        try {
            result = client.callTool(CallToolRequest.builder(tool).arguments(Map.of()).build());
        } catch (RuntimeException cause) {
            throw new CourseContextUnavailableException(cause);
        }
        if (result == null) {
            throw new InvalidCourseResponseException();
        }
        if (Boolean.TRUE.equals(result.isError())) {
            throw new CourseContextUnavailableException();
        }
        if (!(result.structuredContent() instanceof Map<?, ?> data)) {
            throw new InvalidCourseResponseException();
        }
        if (data.isEmpty()) {
            return Optional.empty();
        }
        if (data.size() != 1 || !(data.get(field) instanceof Map<?, ?> value)
                || !value.keySet().equals(keys) || !value.values().stream().allMatch(String.class::isInstance)) {
            throw new InvalidCourseResponseException();
        }
        return Optional.of(value);
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            if (!client.closeGracefully()) {
                client.close();
            }
        }
    }
}
