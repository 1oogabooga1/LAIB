package dev.wuxin.mcp;

import dev.wuxin.mcp.config.CourseDatabase;
import dev.wuxin.mcp.model.CourseScope;
import dev.wuxin.mcp.provider.CourseContextProvider;
import dev.wuxin.mcp.provider.LocalCourseAdapter;
import dev.wuxin.mcp.provider.PostgresCourseAdapter;
import liquibase.exception.LiquibaseException;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.util.Map;

/** One STDIO process and one provider per hint request, or a standalone migration. */
@SpringBootApplication(proxyBeanMethods = false)
public class CourseServer {
    public static void main(String[] args) throws LiquibaseException {
        if (args.length == 1 && "--migrate".equals(args[0])) {
            CourseDatabase.migrate();
            return;
        }
        // The agent can launch this process from a directory with its own application.properties.
        var app = new SpringApplication(CourseServer.class);
        app.setDefaultProperties(Map.of("spring.config.location", "classpath:/wuxin/application.properties"));
        app.run(args);
    }

    @Bean
    CourseContextProvider courseContext() {
        // Treat IDs literally, without Spring property placeholder expansion.
        var scope = new CourseScope(System.getenv("WUXIN_STUDENT_ID"), System.getenv("WUXIN_TASK_ID"));
        return switch (System.getenv("WUXIN_SOURCE")) {
            case "demo" -> new LocalCourseAdapter(scope);
            case "postgres" -> new PostgresCourseAdapter(CourseDatabase.readOnlyClient(), scope);
            case null, default -> throw new IllegalArgumentException("Set WUXIN_SOURCE to demo or postgres");
        };
    }
}
