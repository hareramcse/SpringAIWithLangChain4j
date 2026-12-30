# iterative-workflow

A Spring Boot application that demonstrates an **iterative refine loop** using [LangGraph4j](https://github.com/bsorrentino/langgraph4j) and [LangChain4j](https://docs.langchain4j.dev/). Given a topic, the system repeatedly **generates or rewrites** a short social-style post, **evaluates** it with a separate LLM pass acting as critic, and **optimizes** the draft when the critic asks for improvements—until the post is approved or a maximum iteration count is reached.

REST API and UI run on port **8081**.

**Stack:** Spring Boot · LangGraph4j (conditional edges + loop) · LangChain4j (generate / evaluate / optimize)

---

## Why an iterative workflow?

A single LLM call often returns a first draft that is “good enough” only sometimes. When you care about quality—marketing copy, summaries, specs, code snippets—you can separate roles:

1. **Writer** — produce or revise content.
2. **Critic** — score the draft and give concrete feedback.
3. **Router** — decide whether to stop or run another revision pass.

This app implements that pattern as an explicit graph instead of hiding the loop in imperative code. You can see every draft, every verdict, and every feedback string in the API response and in the UI table.

---

## Graph structure

```text
START → generate → evaluate ─┬→ END   (approved or iteration limit)
                              │
                              └→ optimize → evaluate  (repeat)
```

| Node | Role |
|------|------|
| `generate` | First draft for the topic (only on the first pass through the graph). |
| `evaluate` | Critic returns structured outcome: `APPROVED` or `NEEDS_IMPROVEMENT` plus feedback text. |
| `optimize` | Rewrites the latest draft using critic feedback. |

**Conditional routing** (`routeEvaluation`) sends execution to `END` when:

- The critic returns `APPROVED`, subject to the minimum-revision rule below, or
- Current iteration ≥ `maxIteration`.

Otherwise execution goes to `optimize`, then back to `evaluate`.

### Minimum one revision when `maxIteration > 1`

If you allow more than one iteration, the graph **does not** end on the first `APPROVED` until at least two post versions exist (`postHistory` size ≥ 2). That guarantees you see feedback acted on at least once—not an instant pass on draft v1 when you expected a refine loop.

---

## State (what the graph remembers)

| Field | Purpose |
|-------|---------|
| `topic` | User-supplied subject |
| `maxIteration` | Upper bound on loop rounds |
| `iteration` | Current loop counter |
| `postHistory` | Append-only list of every draft version |
| `feedbackHistory` | Append-only critic feedback aligned with evaluate steps |
| `evaluationHistory` | Append-only list of `APPROVED` / `NEEDS_IMPROVEMENT` per evaluate node |
| `evaluation`, `feedback` | Latest critic outcome (also used for routing) |

Histories use LangGraph4j **appender** channels so each node adds to a list without overwriting prior entries.

---

## Example run

**Request**

```http
POST /api/posts/run
Content-Type: application/json

{
  "topic": "agentic AI",
  "maxIteration": 5
}
```

**Typical mock-mode story** (deterministic, no API key):

| Round | Post stage | Critic verdict | Feedback (illustrative) |
|-------|------------|----------------|-------------------------|
| 1 | Initial draft (v1) | `NEEDS_IMPROVEMENT` | e.g. punchline too weak |
| 2 | Optimized draft (v2) | `APPROVED` | Loop stops |

**Response highlights**

- `finalPost` — text of the last draft in `postHistory`.
- `evaluation` — last verdict.
- `iteration` / `maxIteration` — progress vs cap.
- `postHistory`, `feedbackHistory`, `evaluationHistory` — full audit trail.

If the critic never approves, the loop stops when `iteration >= maxIteration`; you still receive the last draft and all histories.

The UI renders a **round-by-round table** (verdict, post snippet, feedback).

---

## Configuration

| Setting | Default | Effect |
|---------|---------|--------|
| `server.port` | `8081` | HTTP port |
| `app.llm.mock` | `true` | Fixed two-round demo via `MockPostLlmClient` |
| `langchain4j.open-ai.chat-model.*` | from env | Live model when mock is off |

**Mock mode (default):** Reject first draft, approve after optimize—no `OPENAI_API_KEY` required.

**Live OpenAI:**

1. Set `OPENAI_API_KEY` (optional: `OPENAI_MODEL`, default `gpt-4o-mini`).
2. Use profile `development` or set `LLM_MOCK=false`.
3. See `env.example`.

Evaluation in live mode expects the critic model to return parseable structured JSON; see `OpenAiPostLlmClient` for parsing rules.

---

## Run and test

```bash
mvn spring-boot:run
```

| Resource | URL |
|----------|-----|
| Web UI | http://localhost:8081/ |
| API | `POST /api/posts/run` |
| Health | http://localhost:8081/actuator/health |

**UI inputs:** topic (text), max iterations (number; use at least **2** if you want to observe the optimize path under the minimum-revision rule).

```bash
mvn test
```

Tests run with `app.llm.mock=true`.

---

## Project layout (main code)

| Area | Responsibility |
|------|----------------|
| `workflow/PostWorkflowGraphFactory.java` | Nodes, edges, conditional route |
| `workflow/PostWorkflowState.java` | Schema + history channels |
| `workflow/PostWorkflowService.java` | Builds initial state, invokes graph |
| `llm/PostLlmClient.java` | Generate, evaluate, optimize operations |
| `llm/MockPostLlmClient.java` / `OpenAiPostLlmClient.java` | Mock vs OpenAI |
| `api/PostWorkflowController.java` | `POST /api/posts/run` |
| `domain/EvaluationOutcome.java` | `APPROVED`, `NEEDS_IMPROVEMENT` |

Implementation and extension ideas: [LEARNING.md](LEARNING.md).

---

## How this differs from a linear workflow

| Pattern | This app (`iterative-workflow`) | `sequential-workflow` (port 8082) |
|---------|--------------------------------|-----------------------------------|
| Edges | Loop back from evaluate to optimize | Always forward |
| Stopping | Critic + iteration cap | Fixed node count |
| Typical use | Quality via revision | Fixed pipeline or single/chained LLM calls |

For human approval mid-flight (travel booking), see **travel-agent** on port **8080**.