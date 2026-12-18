package dev.wuxin.agent.mcp;

import dev.wuxin.agent.exception.CourseContextUnavailableException;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.Implementation;
import org.springframework.ai.mcp.client.common.autoconfigure.configurer.McpSyncClientConfigurer;
import org.springframework.ai.mcp.client.common.autoconfigure.properties.McpClientCommonProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/** Shares Spring AI configuration only. Each open creates a separate server process. */
@Component
public final class CourseClientFactory {
    private final McpSyncClientConfigurer configurer;
    private final McpClientCommonProperties properties;

    public CourseClientFactory(McpSyncClientConfigurer configurer, McpClientCommonProperties properties) {
        this.configurer = configurer;
        this.properties = properties;
    }

    /**
     * The trusted backend supplies the command and scope. Use try-with-resources
     * for exactly one hint request, even when the next hint is for the same task.
     */
    public McpClientAdapter open(ServerParameters server) {
        // The SDK can report a failed process launch as an initialization timeout.
        // Leave bare command names to the operating system's PATH lookup.
        String command = server.getCommand();
        Path executable = Path.of(command);
        if (command.isBlank() || (executable.isAbsolute()
                && (!Files.isRegularFile(executable) || !Files.isExecutable(executable)))) {
            throw new IllegalArgumentException("Invalid course server executable");
        }
        var timeout = properties.getRequestTimeout();
        if (timeout == null || !timeout.isPositive()) {
            throw new IllegalArgumentException("A positive MCP timeout is required");
        }
        var transport = new StdioClientTransport(server, McpJsonDefaults.getMapper()) {
            @Override
            protected ProcessBuilder getProcessBuilder() {
                // Inherit only the SDK's basic OS variables and the supplied server configuration.
                var process = new ProcessBuilder();
                process.environment().clear();
                return process;
            }
        };

        McpSyncClient client;
        try {
            var spec = McpClient.sync(transport)
                    .clientInfo(Implementation.builder(properties.getName(), properties.getVersion()).build())
                    .initializationTimeout(timeout)
                    .requestTimeout(timeout);
            client = configurer.configure("wuxin-course", spec).build();
        } catch (RuntimeException failure) {
            transport.close();
            throw failure;
        }

        var adapter = new McpClientAdapter(client);
        try {
            client.initialize();
            return adapter;
        } catch (RuntimeException failure) {
            adapter.close();
            throw new CourseContextUnavailableException(failure);
        }
    }
}
