package dev.laib.mcp;

import dev.laib.mcp.config.CourseDatabase;
import dev.laib.mcp.model.CourseScope;
import dev.laib.mcp.provider.CourseContextProvider;
import dev.laib.mcp.provider.LocalCourseAdapter;
import dev.laib.mcp.provider.PostgresCourseAdapter;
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
        app.setDefaultProperties(Map.of("spring.config.location", "classpath:/laib/application.properties"));
        app.run(args);
    }

    @Bean
    CourseContextProvider courseContext() {
        // Treat IDs literally, without Spring property placeholder expansion.
        var scope = new CourseScope(System.getenv("LAIB_STUDENT_ID"), System.getenv("LAIB_TASK_ID"));
        return switch (System.getenv("LAIB_SOURCE")) {
            case "demo" -> new LocalCourseAdapter(scope);
            case "postgres" -> new PostgresCourseAdapter(CourseDatabase.readOnlyClient(), scope);
            case null, default -> throw new IllegalArgumentException("Set LAIB_SOURCE to demo or postgres");
        };
    }
}
