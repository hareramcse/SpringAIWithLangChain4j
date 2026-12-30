# sequential-workflow

A Spring Boot learning application that runs **three linear workflows** with [LangGraph4j](https://github.com/bsorrentino/langgraph4j). Each workflow is a simple graph: execution always moves from **START** through one or more **nodes**, then **END**. There are no loops and no conditional branches.

The app exposes REST APIs and a small browser UI on port **8082** so you can trigger each workflow and inspect the result.

**Stack:** Spring Boot · LangGraph4j (`StateGraph`, checkpoints) · LangChain4j (OpenAI chat model for LLM steps)

---

## Why sequential workflows?

Many real tasks are a **fixed pipeline**: convert data, then classify it; or ask a model once; or run two prompts where the second needs the first’s output.

You could chain that logic in plain Java or in one big prompt. A graph-based approach instead:

- Gives each step a **name** and a clear responsibility.
- Keeps **one shared state object** that nodes read and update incrementally.
- Uses the **same compile / invoke** pattern you will use later for loops, parallelism, or human-in-the-loop.

This project stays intentionally small so that pattern is easy to see before you open more complex demos in the same repository.

---

## Application overview

The server hosts **three independent graphs**. They share infrastructure (`GraphInvoker`, `MemorySaver`, `SequentialLlmClient`) but do not call each other.

| Workflow | Package | Uses LLM? | Purpose |
|----------|---------|-----------|---------|
| Temperature | `workflow.temperature` | No | Deterministic math + labeling |
| Q&A | `workflow.qa` | Yes (1 node) | Question → answer |
| Blog | `workflow.blog` | Yes (2 nodes) | Title → outline → full article |

### Request flow (all workflows)

1. HTTP `POST` hits `SequentialWorkflowController`.
2. `SequentialWorkflowService` builds initial state from the JSON body.
3. `GraphInvoker` runs `compiledGraph.invokeSync(...)` with a new thread id.
4. Final state is mapped to a response DTO and returned as JSON (HTTP 201).

The home page (`GET /`) calls the same endpoints from JavaScript.

---

## Workflow 1 — Temperature conversion

**Graph:**

```text
START → convert_temp → label_weather → END
```

**State fields**

| Key | Set by | Meaning |
|-----|--------|---------|
| `temp_celsius` | API input | Temperature in °C |
| `temp_fahrenheit` | `convert_temp` | Converted value |
| `weather_status` | `label_weather` | Human-readable band |

**Node behavior**

- **`convert_temp`** — Computes Fahrenheit: \(F = C \times \frac{9}{5} + 32\), rounded to two decimal places.
- **`label_weather`** — Reads Fahrenheit and sets status using fixed bands:

| Fahrenheit | `weather_status` |
|------------|------------------|
| &lt; 50 | Cold |
| 50 ≤ F &lt; 77 | Mild |
| 77 ≤ F &lt; 95 | Hot |
| ≥ 95 | Extreme Heat |

**API**

```http
POST /api/workflows/temperature
Content-Type: application/json

{ "tempCelsius": 25 }
```

**Example response**

```json
{
  "tempCelsius": 25,
  "tempFahrenheit": 77,
  "weatherStatus": "Hot"
}
```

This workflow shows that LangGraph nodes do not have to call an LLM—they are normal Java functions that return a partial state update (`Map<String, Object>`).

---

## Workflow 2 — Simple Q&A

**Graph:**

```text
START → llm_qa → END
```

**State fields**

| Key | Set by | Meaning |
|-----|--------|---------|
| `question` | API input | User question |
| `answer` | `llm_qa` | Model (or mock) reply |

**Node behavior**

- **`llm_qa`** — Calls `SequentialLlmClient.answerQuestion(question)` and writes the text to `answer`.

**API**

```http
POST /api/workflows/qa
Content-Type: application/json

{ "question": "Who created Python?" }
```

**Example response**

```json
{
  "question": "Who created Python?",
  "answer": "..."
}
```

In **mock mode** the answer is deterministic stub text (no API key). With **live OpenAI**, the same graph uses your configured chat model.

---

## Workflow 3 — Prompt chaining (blog)

**Graph:**

```text
START → create_outline → create_blog → END
```

**State fields**

| Key | Set by | Meaning |
|-----|--------|---------|
| `title` | API input | Blog subject |
| `outline` | `create_outline` | Structured sections |
| `content` | `create_blog` | Full draft using title + outline |

**Node behavior**

- **`create_outline`** — Prompts the LLM to produce an outline for `title`.
- **`create_blog`** — Prompts again with both `title` and `outline` so the second step explicitly builds on the first (chaining without ad-hoc string plumbing in the controller).

**API**

```http
POST /api/workflows/blog
Content-Type: application/json

{ "title": "The future of agentic AI" }
```

**Example response shape**

```json
{
  "title": "The future of agentic AI",
  "outline": "1. Introduction …\n2. Key trends …",
  "content": "# The future of agentic AI\n\n..."
}
```

The UI shows **outline** and **content** in one panel so you can compare the two LLM stages.

---

## Configuration

| Setting | Default | Effect |
|---------|---------|--------|
| `server.port` | `8082` | HTTP port |
| `app.llm.mock` | `true` | Use `MockSequentialLlmClient` (no network) |
| `langchain4j.open-ai.chat-model.*` | from env | Used when mock is `false` |

**Mock mode (default):** Safe for local dev and `mvn test`; temperature math is always real; QA/blog return predictable stub content.

**Live OpenAI:**

1. Set `OPENAI_API_KEY` (and optionally `OPENAI_MODEL`, default `gpt-4o-mini`).
2. Activate profile `development` (`application-development.yml` sets `app.llm.mock: false`).
3. Or set `LLM_MOCK=false` explicitly.

See `env.example` for variable names.

---

## Run and test

From the `sequential-workflow` directory:

```bash
mvn spring-boot:run
```

| Resource | URL |
|----------|-----|
| Web UI | http://localhost:8082/ |
| Health | http://localhost:8082/actuator/health |

```bash
mvn test
```

Tests force `app.llm.mock=true` so CI does not need an API key.

---

## Project layout (main code)

| Area | Responsibility |
|------|----------------|
| `workflow/temperature/*` | Temperature graph + state |
| `workflow/qa/*` | Single-node LLM Q&A |
| `workflow/blog/*` | Two-node prompt chain |
| `workflow/GraphInvoker.java` | Shared `invokeSync` wrapper |
| `workflow/SequentialWorkflowService.java` | Orchestration per workflow |
| `llm/SequentialLlmClient.java` | Abstraction over mock vs OpenAI |
| `api/SequentialWorkflowController.java` | REST mapping |
| `config/LangGraphConfig.java` | `MemorySaver` checkpoint bean |

Deeper notes on extending graphs and comparing patterns: [LEARNING.md](LEARNING.md).