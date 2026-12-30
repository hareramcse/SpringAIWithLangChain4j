# Learning guide — sequential workflows

This module mirrors the three **linear** LangGraph notebooks in  
`AIWorkbench/agentic-ai/sequentical-workflow`.

## 1. Temperature (`workflow.temperature`)

- **State:** `temp_celsius`, `temp_fahrenheit`, `weather_status`
- **Nodes:** Java only — same thresholds as Python (`< 50` Cold, `< 77` Mild, `< 95` Hot, else Extreme Heat)
- **Takeaway:** LangGraph is not only for LLMs; any step can be a function that returns a partial state update.

## 2. Simple QA (`workflow.qa`)

- **State:** `question`, `answer`
- **Graph:** START → `llm_qa` → END
- **Takeaway:** Minimal graph — one tool/LLM node wired as the whole workflow.

## 3. Prompt chaining (`workflow.blog`)

- **State:** `title`, `outline`, `content`
- **Graph:** START → `create_outline` → `create_blog` → END
- **Takeaway:** Later nodes read earlier fields from shared state; this is “prompt chaining” without manual glue code.

## Code map (Java)

| Python idea | Java |
|-------------|------|
| `StateGraph` + `compile` | `*GraphFactory` + `CompileConfig` + `MemorySaver` |
| `graph.invoke({...})` | `GraphInvoker.invoke(compiledGraph, initMap)` |
| `ChatOpenAI` | `SequentialLlmClient` → `MockSequentialLlmClient` or `OpenAiSequentialLlmClient` |

## Compare the three demos in this repo

| Module | Port | Pattern |
|--------|------|---------|
| `sequential-workflow` | 8082 | A → B → (C), always forward |
| `iterative-workflow` | 8081 | generate → evaluate → optimize (loop) |
| `travel-agent` | 8080 | interrupts + `step` API for human approval |

Run tests: `mvn test` (uses `app.llm.mock=true` so no API key is required).