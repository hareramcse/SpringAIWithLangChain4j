# Learning guide — sequential-workflow

This document complements [README.md](README.md) with implementation detail and study paths inside the codebase.

## Core LangGraph4j ideas used here

### State schema

Each workflow defines a `*State` class extending `AgentState` and a static `SCHEMA` map (`Channels.bare()` for replace-on-write fields). Initial values come from the REST request; each node returns only the keys it changes.

### Graph factory

Each `*GraphFactory`:

1. Builds a `StateGraph` with nodes (`node_async`) and fixed edges (`START` → … → `END`).
2. Compiles once with `CompileConfig` and the shared `MemorySaver` bean.
3. Caches the `CompiledGraph` for reuse under load.

### Invocation

`GraphInvoker.invoke(graph, initMap)` assigns a random `threadId` in `RunnableConfig`, calls `invokeSync`, and returns the final state. Sequential runs do not need checkpoint resume, but compiling with a saver matches how larger apps persist interrupted graphs.

---

## Walkthrough by workflow

### Temperature

Study order:

1. `TemperatureState.java` — fields and accessors.
2. `TemperatureGraphFactory.java` — pure Java `convertTemp` / `labelWeather`.
3. `SequentialWorkflowService.runTemperature` — single input key.

**Exercise:** Add a node `summarize` after `label_weather` that sets a one-line `summary` string (e.g. “25°C (77°F): Hot”). Practice adding a node without touching the REST contract until you choose to expose the new field.

### Q&A

Study order:

1. `QaGraphFactory.llmQa` — thin wrapper around `SequentialLlmClient`.
2. `MockSequentialLlmClient` vs `OpenAiSequentialLlmClient` — `@ConditionalOnProperty` on `app.llm.mock`.

**Exercise:** Log the prompt sent to the model in development only (avoid logging in production if prompts may contain secrets).

### Blog (prompt chaining)

Study order:

1. `createOutline` — writes only `outline`.
2. `createBlog` — reads `title` and `outline` from state before calling the LLM.

**Exercise:** Add a third node `create_title_suggestion` before outline that requires a new input field `topic`—practice extending schema and API together.

---

## LLM layer

| Class | When active |
|-------|-------------|
| `MockSequentialLlmClient` | `app.llm.mock=true` (default) |
| `OpenAiSequentialLlmClient` | `app.llm.mock=false` |

All graph nodes depend on `SequentialLlmClient`, not on Spring AI or raw HTTP, so swapping providers means one new `@Component` implementation.

---

## REST and UI

- Controller: `SequentialWorkflowController` — one POST per workflow under `/api/workflows/*`.
- UI: `templates/sequential.html` + `static/js/sequential.js` — three panels, no framework; useful for manual demos.

---

## Tests

`SequentialWorkflowServiceTest` loads the full Spring context with `app.llm.mock=true` and asserts:

- 25°C → 77°F and `Hot` label.
- QA answer contains mock signature text.
- Blog response includes outline and content.

Use these tests as examples when you add a fourth workflow.

---

## Where to go next in this repo

| Application | Port | Idea |
|-------------|------|------|
| **sequential-workflow** | 8082 | Linear pipelines (this app) |
| **iterative-workflow** | 8081 | Evaluate / optimize loop with conditional edges |
| **travel-agent** | 8080 | Pauses for human input and resumes with `step` |

Read those README files when you are ready to add routing, cycles, or interrupts to your own graphs.