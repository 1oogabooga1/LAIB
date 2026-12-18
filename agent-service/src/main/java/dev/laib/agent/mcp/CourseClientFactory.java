package dev.laib.agent.mcp;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.Implementation;
import org.springframework.ai.mcp.client.common.autoconfigure.configurer.McpSyncClientConfigurer;
import org.springframework.ai.mcp.client.common.autoconfigure.properties.McpClientCommonProperties;
import org.springframework.stereotype.Component;

/** Share Spring AI configuration across sessions without sharing student-bound transports. */
@Component
public final class CourseClientFactory {
    private final McpSyncClientConfigurer configurer;
    private final McpClientCommonProperties properties;

    public CourseClientFactory(McpSyncClientConfigurer configurer, McpClientCommonProperties properties) {
        this.configurer = configurer;
        this.properties = properties;
    }

    /** The trusted backend supplies the server command and student/task environment. */
    public McpClientAdapter open(ServerParameters server) {
        var transport = new StdioClientTransport(server, McpJsonDefaults.getMapper()) {
            @Override
            protected ProcessBuilder getProcessBuilder() {
                // Inherit only the SDK's basic OS variables and the supplied server configuration.
                var process = new ProcessBuilder();
                process.environment().clear();
                return process;
            }
        };
        var spec = McpClient.sync(transport)
                .clientInfo(Implementation.builder(properties.getName(), properties.getVersion()).build())
                .requestTimeout(properties.getRequestTimeout());
        var client = configurer.configure("laib-course", spec).build();
        try {
            client.initialize();
            return new McpClientAdapter(client);
        } catch (RuntimeException e) {
            client.close();
            throw e;
        }
    }
}
