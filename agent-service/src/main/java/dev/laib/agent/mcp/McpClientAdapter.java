package dev.laib.agent.mcp;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;

import java.util.Map;
import java.util.Optional;

/** One instance per authenticated student and active task. Never share across sessions. */
public final class McpClientAdapter implements AutoCloseable {
    public record Task(String statement, String topic) {}
    public record Attempt(String code) {}
    public record Feedback(String verdict, String diagnostics) {}

    private final McpSyncClient client;

    McpClientAdapter(McpSyncClient client) {
        this.client = client;
    }

    public Task currentTask() {
        return read("get_current_task", "task", Task.class)
                .orElseThrow(() -> new IllegalStateException("Missing current task"));
    }

    public Optional<Attempt> myAttempt() {
        return read("get_my_attempt", "attempt", Attempt.class);
    }

    public Optional<Feedback> visibleFeedback() {
        return read("get_visible_feedback", "feedback", Feedback.class);
    }

    private <T> Optional<T> read(String tool, String field, Class<T> type) {
        var result = client.callTool(CallToolRequest.builder(tool).arguments(Map.of()).build());
        if (Boolean.TRUE.equals(result.isError()) || !(result.structuredContent() instanceof Map<?, ?> data)) {
            throw new IllegalStateException("Course context unavailable");
        }
        if (data.isEmpty()) {
            return Optional.empty();
        }
        if (data.size() != 1 || data.get(field) == null) {
            throw new IllegalStateException("Unexpected course response");
        }
        return Optional.of(McpJsonDefaults.getMapper().convertValue(data.get(field), type));
    }

    @Override
    public void close() {
        client.closeGracefully();
    }
}
