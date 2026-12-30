# sequential-workflow

A Spring Boot application on port **8082** that demonstrates one **linear** LangGraph4j workflow: **blog prompt chaining**. You supply a title; the graph runs two LLM steps in order—outline, then full article—and returns both artifacts.

**Stack:** Spring Boot · LangGraph4j · LangChain4j (OpenAI-compatible chat model)

---

## The use case: chained prompts

Writing a long-form post in a single prompt often produces shallow or wandering text. A common pattern is to **decompose** the work:

1. **Plan** — ask the model for a structured outline (sections, beats, scope).
2. **Draft** — ask again with that outline in context so the second answer stays on structure.

This app implements that as an explicit graph instead of manual string passing in a controller. Shared **state** carries `title`, then `outline`, then `content`. Each step is a named node; edges always go forward—there is no branching and no loop.

That is the definition of a **sequential workflow**: fixed topology, each node may read everything earlier nodes wrote.

---

## Graph

```text
START → create_outline → create_blog → END
```

| Node | Reads | Writes |
|------|--------|--------|
| `create_outline` | `title` | `outline` |
| `create_blog` | `title`, `outline` | `content` |

LangGraph4j invokes nodes through `node_async`; `GraphInvoker` calls `invokeSync` once per HTTP request with a fresh `threadId`.

---

## State and API

**Request**

```http
POST /api/blog/run
Content-Type: application/json

{ "title": "The future of agentic AI" }
```

**Response**

| Field | Meaning |
|-------|---------|
| `title` | Echo of input |
| `outline` | First-node output (sections / bullets) |
| `content` | Second-node draft built from title + outline |

**Example (mock mode)**

The default mock client returns a numbered outline and a short stub article so you can learn the flow without an API key. With **live OpenAI**, set `OPENAI_API_KEY`, `LLM_MOCK=false`, and optionally `SPRING_PROFILES_ACTIVE=development` (see `env.example`).

---

## Why this matters for larger systems

- **Testability** — you can unit-test the graph with a mock `SequentialLlmClient` and assert state after each node.
- **Observability** — node names show up in logs and future tracing as clear stages (`create_outline` vs a generic `callLlm`).
- **Evolution** — adding a third step (e.g. `edit_for_tone`) is a new node and edge, not a growing method.

Other demos in this repository use the same LangGraph4j compile/invoke model for **parallel** fan-out (port 8083), **conditional** routing (8084), and **iterative** loops (8081).

---

## Run and test

```bash
mvn spring-boot:run
```

| Resource | URL |
|----------|-----|
| UI | http://localhost:8082/ |
| API | `POST /api/blog/run` |
| Health | http://localhost:8082/actuator/health |

```bash
mvn test
```

Implementation notes: [LEARNING.md](LEARNING.md).