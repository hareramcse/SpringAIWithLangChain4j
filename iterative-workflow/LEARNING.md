# Iterative workflow (Java)

Java port of the Python notebook `AIWorkbench/agentic-ai/iterative-workflow/8_Iterative_Workflows.ipynb`.

## Graph

```text
START → generate → evaluate →┬→ END (approved or max iterations)
                               └→ optimize → evaluate (loop)
```

| Node | LangChain4j | Role |
|------|-------------|------|
| `generate` | `PostGenerator` | First Facebook-style post for topic |
| `evaluate` | `PostEvaluator` | Structured `PostEvaluation` |
| `optimize` | `PostOptimizer` | Rewrite using feedback |

## Files

| File | Purpose |
|------|---------|
| `workflow/PostWorkflowGraphFactory.java` | LangGraph4j `StateGraph` + conditional edge |
| `workflow/PostWorkflowState.java` | State + `Channels.appender` for histories |
| `workflow/PostWorkflowService.java` | `invokeSync` driver |
| `llm/OpenAiPostLlmClient.java` | `ChatModel` + JSON evaluation parse |
| `llm/MockPostLlmClient.java` | No API key (default `app.llm.mock=true`) |

## Run

```bash
cd iterative-workflow
mvn spring-boot:run
```

- UI: http://localhost:8081/
- API: `POST /api/posts/run` `{ "topic": "agentic AI", "maxIteration": 5 }`  
  Response includes `postHistory`, `feedbackHistory`, and **`evaluationHistory`** (one `APPROVED` / `NEEDS_IMPROVEMENT` per evaluate node).

Live OpenAI: `set SPRING_PROFILES_ACTIVE=development` and `OPENAI_API_KEY` in `.env` (`app.llm.mock=false` in `application-development.yml`).