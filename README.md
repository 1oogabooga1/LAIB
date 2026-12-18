<h1 align="center">LAIB · Lexue AI Bridge</h1>

<p align="center">
  <strong>Can one small test case help a student find a bug in C without giving away the fix?</strong>
</p>

<p align="center">
  <img alt="Stage: project setup" src="https://img.shields.io/badge/stage-project_setup-6956B8?style=flat-square">
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-D05A25?style=flat-square">
  <img alt="Maven 3.10.3" src="https://img.shields.io/badge/Maven-3.10.3-147D76?style=flat-square">
</p>

<p align="center">
  <a href="#two-programs-one-score">Example</a> ·
  <a href="#how-hint-verification-would-work">Design</a> ·
  <a href="#getting-started">Getting started</a> ·
  <a href="#roadmap">Roadmap</a>
</p>

LAIB is a student research project at Beijing Institute of Technology. We are exploring how an AI tutor can help beginners debug C programs. The goal is to give each student a small, verified example they can trace by hand.

## Two programs, one score

Two functions try to find the largest number in an array. On the same ten tests, both score **7/10**. A different input reveals each bug.

| Test input | Expected maximum | Program A | Program B |
|:---|---:|---:|---:|
| `[-8, -3, -5]` | `-3` | **`0` ✗** | `-3` ✓ |
| `[2, 4, 9]` | `9` | `9` ✓ | **`4` ✗** |

> **Hint for A** · Trace `[-8, -3, -5]`. What value does the running maximum hold before and after each comparison?
>
> **Hint for B** · Trace `[2, 4, 9]`. Which array indices does the loop actually visit?

We wrote these hints by hand. In the experiment, we will measure how often a model finds a test that **fails on the target program and passes on the other**.

## How hint verification would work

```mermaid
flowchart TD
    A["Read permitted task details and student code"] --> B["Propose a small test input"]
    B --> C["Run the program in isolation"]
    C --> D{"Does the output differ from the reference?"}
    D -->|Yes| E["Apply the hint policy and show allowed details"]
    D -->|No or inconclusive| F["Withhold this input"]
```

Instructors could disable hints, allow only the test input, or allow an accompanying question. The first experiments will use exercises and programs written by the team. Live Lexue access requires university approval. Hidden tests and submission actions are outside the scope of the project.

## Getting started

**Current status** · The [Spring Boot and Spring AI demo](mcp-server/README.md) reads a synthetic exercise, student code and visible feedback without a BIT login. Hint generation is still planned.

| Module | Responsibility |
|:---|:---|
| [`agent-service`](agent-service/pom.xml) | Expose [CourseContext](agent-service/src/main/java/dev/laib/agent/course/CourseContext.java) through a request-scoped MCP adapter. Tutor orchestration and hint policy are planned. |
| [`mcp-server`](mcp-server/README.md) | Provide read-only access to permitted course context through the Model Context Protocol (MCP). |

From the repository root, use **JDK 21** and the included [Maven Wrapper](.mvn/wrapper/maven-wrapper.properties). The first run may need internet access to download Maven.

```sh
./mvnw -v
./mvnw clean verify
```

In PowerShell, use `.\mvnw.cmd` in place of `./mvnw`. The tests start local MCP processes. The [PostgreSQL tests](mcp-server/README.md#testing) require a disposable database or an opt-in Testcontainers run.

Open a fresh [course client](mcp-server/README.md#agent-integration) for each hint, even for the same student and exercise. The first code or feedback read selects one submission for that request. Each read checks access again. The demo has no login, hint generator or live Lexue connection.

## Roadmap

- [x] Set up the [multi-module Maven build](pom.xml) and wrapper.
- [ ] Add the paired C programs and their ten test cases so anyone can reproduce the example.
- [ ] Generate a hint for one exercise using local course data.
- [ ] Check the proposed input in an isolated environment before showing it.
- [ ] Compare upfront context with on-demand MCP tools, each with verification enabled and disabled.
