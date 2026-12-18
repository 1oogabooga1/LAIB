# Course context over MCP

The backend starts one Java process over stdio for one authenticated student and one active exercise. It must derive both IDs from the trusted session and close the client when either changes. Never accept a command, environment, database URL or scope from the model or the browser. The demo has no login and uses synthetic data only.

| Tool | Structured result |
|---|---|
| `get_current_task()` | `task` with `statement` and `topic` |
| `get_my_attempt()` | `attempt` with `code`, or `{}` before the first attempt |
| `get_visible_feedback()` | `feedback` with `verdict` and `diagnostics`, or `{}` until feedback is published for the latest attempt |

All three reject arguments. The server also returns the same JSON as text. A denied read or data failure returns an MCP tool error. Stop the hint request on error. If the attempt is empty, ask the learner to try first. Treat code and diagnostics as untrusted data.

## Local demo

Run from the repository root with JDK 21. The first command tests both sides over stdio. The remaining commands prepare and run the standalone MCP process for a client to launch.

```sh
./mvnw verify
./mvnw -pl mcp-server package dependency:copy-dependencies -DincludeScope=runtime
CP='mcp-server/target/mcp-server-0.1.0-SNAPSHOT.jar:mcp-server/target/dependency/*'
LAIB_SOURCE=demo LAIB_STUDENT_ID=demo-a LAIB_TASK_ID=array-max \
  java -cp "$CP" dev.laib.mcp.CourseServer
```

The process waits for MCP messages on stdin. Close stdin to exit. On Windows use `;` between classpath entries. For `array-max`, choose `demo-a` for the zero-initialization bug, `demo-b` for the skipped last element or `demo-new` for no attempt.

The [agent integration test](../agent-service/src/test/java/dev/laib/agent/mcp/McpClientAdapterTest.java) shows how to configure `ServerParameters` and use `McpClientAdapter` with try-with-resources. For deployment, use the packaged classpath above with absolute paths. The server JAR is a test-only dependency of the agent.

## PostgreSQL

Use a dedicated test database. Set `LAIB_TEST_DB_URL` to a PostgreSQL JDBC URL, plus `LAIB_TEST_DB_USER` and `LAIB_TEST_DB_PASSWORD`. Run `./mvnw clean verify`. The test creates a uniquely named schema, applies Liquibase twice, exercises access changes and drops that schema. Without the test URL this test is skipped.

For a persistent database, set `LAIB_DB_URL`, `LAIB_DB_USER` and `LAIB_DB_PASSWORD` in the migration environment. Use the classpath from the demo.

```sh
java -cp "$CP" dev.laib.mcp.CourseDatabase
```

The [migration](src/main/resources/db/course.sql) creates empty tables. A trusted importer can populate them separately. Use globally unique task keys and pseudonymous student keys. Enable `course_task.hints_enabled` and grant `task_access.allowed` explicitly. Store only student-visible feedback. Leave `visible_verdict` null and diagnostics empty while grading is pending.

Launch `CourseServer` with `LAIB_SOURCE=postgres`, both scope IDs and the three database variables using a separate role with schema usage and only SELECT on `course_task`, `task_access` and `student_attempt`. Keep migration credentials out of the server environment. Revoke a grant by setting `allowed=false` to preserve attempt history.

Each call rechecks access and reads the latest committed data. Attempts are ordered by submission time, then by ID. Separate calls can observe different attempts if a new one arrives between calls. The backend must recheck hint policy before displaying a hint.

Live Lexue access requires university approval and a confirmed field mapping. A future adapter can implement `CourseContextProvider`. There are no tools for hidden tests, solutions or submission.
