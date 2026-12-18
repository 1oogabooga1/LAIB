package dev.wuxin.agent.mcp;

import dev.wuxin.agent.course.CourseContext;
import dev.wuxin.agent.course.model.VisibleFeedback;
import dev.wuxin.agent.exception.CourseContextUnavailableException;
import dev.wuxin.agent.exception.InvalidCourseResponseException;
import dev.wuxin.mcp.CourseServer;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.json.McpJsonDefaults;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.mcp.client.common.autoconfigure.McpClientAutoConfiguration;
import org.springframework.ai.mcp.client.common.autoconfigure.configurer.McpSyncClientConfigurer;
import org.springframework.ai.mcp.client.common.autoconfigure.properties.McpClientCommonProperties;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class McpClientAdapterTest {
    private final AnnotationConfigApplicationContext context =
            new AnnotationConfigApplicationContext(McpClientAutoConfiguration.class, CourseClientFactory.class);
    private final CourseClientFactory factory = context.getBean(CourseClientFactory.class);

    @AfterAll
    void closeContext() {
        context.close();
    }

    private static ServerParameters.Builder launch(Class<?> entryPoint) {
        var java = ProcessHandle.current().info().command().orElseThrow();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        return ServerParameters.builder(java).args("-cp", classpath, entryPoint.getName());
    }

    private McpClientAdapter open(String student, String task) {
        return factory.open(launch(CourseServer.class)
                .env(Map.of("WUXIN_SOURCE", "demo", "WUXIN_STUDENT_ID", student, "WUXIN_TASK_ID", task))
                .build());
    }

    @Test
    void concurrentSessionsReturnOnlyTheirOwnProgram() {
        try (var a = open("demo-a", "array-max"); var b = open("demo-b", "array-max")) {
            CourseContext course = a;
            assertEquals("C arrays", course.currentTask().topic());
            assertTrue(b.myAttempt().orElseThrow().code().contains("i < n - 1"));
            assertTrue(course.myAttempt().orElseThrow().code().contains("int best = 0"));
            assertEquals(new VisibleFeedback("Wrong Answer", ""), course.visibleFeedback().orElseThrow());
        }
    }

    @Test
    void authorizedBeginnerCanReadTaskButHasNoAttempt() {
        try (var client = open("demo-new", "array-max")) {
            assertFalse(client.currentTask().statement().isBlank());
            assertTrue(client.myAttempt().isEmpty());
            assertTrue(client.visibleFeedback().isEmpty());
        }
    }

    @Test
    void anotherTaskIsDeniedRatherThanTreatedAsANewAttempt() {
        try (var client = open("demo-a", "other")) {
            assertThrows(CourseContextUnavailableException.class, client::currentTask);
            assertThrows(CourseContextUnavailableException.class, client::myAttempt);
            assertThrows(CourseContextUnavailableException.class, client::visibleFeedback);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            task     | {}
            attempt  | {"attempt":{"code":42}}
            attempt  | {"attempt":{"code":null}}
            attempt  | {"attempt":{"code":"C","extra":"unexpected"}}
            attempt  | {"unrelated":{}}
            feedback | {"feedback":{"verdict":"OK"}}
            """)
    void rejectsMalformedPayloads(String tool, String json, @TempDir Path temp) {
        var server = launch(ScriptedServer.class)
                .env(Map.of("PID_FILE", temp.resolve("server.pid").toString(), "PAYLOAD", json)).build();
        try (var client = factory.open(server)) {
            assertThrows(InvalidCourseResponseException.class, () -> {
                switch (tool) {
                    case "task" -> client.currentTask();
                    case "attempt" -> client.myAttempt();
                    case "feedback" -> client.visibleFeedback();
                    default -> throw new AssertionError(tool);
                }
            });
        }
    }

    @Test
    void rpcFailureRetainsItsCauseAndCloseStopsTheProcess(@TempDir Path temp) throws IOException {
        var pid = temp.resolve("server.pid");
        var server = launch(ScriptedServer.class).addEnvVar("PID_FILE", pid.toString()).build();
        var client = factory.open(server);
        try (client) {
            var failure = assertThrows(CourseContextUnavailableException.class, client::myAttempt);
            assertNotNull(failure.getCause());
        }
        assertStopped(pid);
        client.close();
        assertThrows(IllegalStateException.class, client::currentTask);
    }

    @Test
    void failedInitializationStopsThePartiallyStartedProcess(@TempDir Path temp) throws IOException {
        var pid = temp.resolve("failed.pid");
        var server = launch(ScriptedServer.class)
                .env(Map.of("PID_FILE", pid.toString(), "FAIL_INIT", "true")).build();
        var failure = assertThrows(CourseContextUnavailableException.class, () -> factory.open(server));
        assertNotNull(failure.getCause());
        assertStopped(pid);
    }

    @Test
    void missingAbsoluteExecutableIsAConfigurationError(@TempDir Path temp) {
        var server = ServerParameters.builder(temp.resolve("missing").toAbsolutePath().toString()).build();
        assertThrows(IllegalArgumentException.class, () -> factory.open(server));
    }

    @Test
    void invalidTimeoutIsRejectedBeforeStartingTheServer() {
        var properties = new McpClientCommonProperties();
        properties.setRequestTimeout(Duration.ZERO);
        var invalid = new CourseClientFactory(new McpSyncClientConfigurer(List.of()), properties);
        assertThrows(IllegalArgumentException.class, () -> invalid.open(launch(CourseServer.class).build()));
    }

    private static void assertStopped(Path pid) throws IOException {
        long id = Long.parseLong(Files.readString(pid));
        assertFalse(ProcessHandle.of(id).map(ProcessHandle::isAlive).orElse(false));
    }

    /** Sends deliberately invalid replies over a real STDIO connection and waits for client shutdown. */
    static class ScriptedServer {
        public static void main(String[] args) throws IOException {
            Files.writeString(Path.of(System.getenv("PID_FILE")), Long.toString(ProcessHandle.current().pid()));
            var mapper = McpJsonDefaults.getMapper();
            var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            String payload = System.getenv("PAYLOAD");
            String line;
            while ((line = input.readLine()) != null) {
                var request = mapper.readValue(line, Map.class);
                Object id = request.get("id");
                if (id == null) {
                    continue;
                }
                Map<String, ?> response;
                boolean initialize = "initialize".equals(request.get("method"));
                if (System.getenv("FAIL_INIT") != null || (!initialize && payload == null)) {
                    response = Map.of("jsonrpc", "2.0", "id", id, "error",
                            Map.of("code", -32603, "message", "Scripted failure"));
                } else if (initialize) {
                    var params = (Map<?, ?>) request.get("params");
                    response = Map.of("jsonrpc", "2.0", "id", id, "result", Map.of(
                            "protocolVersion", params.get("protocolVersion"),
                            "capabilities", Map.of("tools", Map.of()),
                            "serverInfo", Map.of("name", "test", "version", "1")));
                } else {
                    response = Map.of("jsonrpc", "2.0", "id", id, "result",
                            Map.of("content", List.of(), "structuredContent", mapper.readValue(payload, Map.class)));
                }
                System.out.println(mapper.writeValueAsString(response));
            }
        }
    }
}
