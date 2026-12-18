package dev.laib.agent.mcp;

import dev.laib.mcp.CourseServer;
import io.modelcontextprotocol.client.transport.ServerParameters;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.client.common.autoconfigure.McpClientAutoConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class McpClientAdapterTest {
    private static final AnnotationConfigApplicationContext CONTEXT =
            new AnnotationConfigApplicationContext(McpClientAutoConfiguration.class, CourseClientFactory.class);

    @AfterAll
    static void closeContext() {
        CONTEXT.close();
    }

    private static McpClientAdapter open(String student, String task) {
        var java = Path.of(System.getProperty("java.home"), "bin", "java");
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        return CONTEXT.getBean(CourseClientFactory.class).open(ServerParameters.builder(java.toString())
                .args("-cp", classpath, CourseServer.class.getName())
                .env(Map.of("LAIB_SOURCE", "demo", "LAIB_STUDENT_ID", student, "LAIB_TASK_ID", task))
                .build());
    }

    @Test
    void concurrentSessionsReturnOnlyTheirOwnProgram() {
        try (var a = open("demo-a", "array-max"); var b = open("demo-b", "array-max")) {
            assertEquals("C arrays", a.currentTask().topic());
            assertTrue(b.myAttempt().orElseThrow().code().contains("i < n - 1"));
            assertTrue(a.myAttempt().orElseThrow().code().contains("int best = 0"));
            assertEquals("Wrong Answer", a.visibleFeedback().orElseThrow().verdict());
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
            assertThrows(IllegalStateException.class, client::currentTask);
            assertThrows(IllegalStateException.class, client::myAttempt);
            assertThrows(IllegalStateException.class, client::visibleFeedback);
        }
    }
}
