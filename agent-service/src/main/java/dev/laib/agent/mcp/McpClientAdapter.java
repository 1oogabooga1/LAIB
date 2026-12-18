package dev.laib.agent.mcp;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/** One instance per authenticated student and active task. Never share across sessions. */
public final class McpClientAdapter implements AutoCloseable {
    public record Task(String statement, String topic) {}
    public record Attempt(String code) {}
    public record Feedback(String verdict, String diagnostics) {}

    private final McpSyncClient client;

    /** Only the backend may construct the executable, arguments and session environment. */
    public McpClientAdapter(ServerParameters server) {
        var transport = new StdioClientTransport(server, McpJsonDefaults.getMapper()) {
            @Override
            protected ProcessBuilder getProcessBuilder() {
                // Inherit only the SDK's basic OS variables and the supplied server configuration.
                var process = new ProcessBuilder();
                process.environment().clear();
                return process;
            }
        };
        client = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(15)).build();
        try {
            client.initialize();
        } catch (RuntimeException e) {
            client.close();
            throw e;
        }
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
