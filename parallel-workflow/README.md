# parallel-workflow

A Spring Boot application that demonstrates **parallel execution** in [LangGraph4j](https://github.com/bsorrentino/langgraph4j): several nodes run at the same time after **START**, their outputs are merged into shared state, and a **join** node runs once all branches have finished.

Two workflows are included:

1. **Employee analytics** — three independent Java calculations, then a text summary.
2. **Essay review** — three concurrent LLM “critic” passes (language, analysis, clarity), then a combined verdict and average score.

REST API and UI run on port **8083**.

**Stack:** Spring Boot · LangGraph4j (`ParallelNode`, fan-out / join edges) · LangChain4j (essay critics + summary)

---

## Why parallel workflows?

Some work is **embarrassingly parallel**: salary math, bonus rules, and project rating do not depend on each other; three essay rubrics can be scored independently before anyone reads the combined result.

You could run `CompletableFuture` in one big method (and this repo’s **travel-agent** does that inside a single node for flight + weather). A **graph-level** parallel pattern instead:

- Names each branch as its own node.
- Merges partial state updates through the schema’s **channels** (including list appenders for scores).
- Reuses the same join semantics LangGraph4j uses for larger orchestrations.

This app is the reference for **multiple `addEdge` calls from the same source** and a **single shared next node** as the join.

---

## How LangGraph4j parallel edges work here

From `START` (or any node), call `addEdge(source, target)` **more than once** with the same `source`. At compile time LangGraph4j builds a synthetic `ParallelNode` that:

1. Runs all branch node actions concurrently (`CompletableFuture.allOf`).
2. Merges each branch’s returned `Map<String, Object>` into the shared state.

**Join rule:** every branch must point to the **same** successor node (or `END`). That successor is the join step.

Example shape used in both workflows:

```text
        ┌── branch A ──┐
START ──┼── branch B ──┼──► join_node ──► END
        └── branch C ──┘
```

Conditional edges are not allowed on parallel branches; keep routing after the join if needed.

---

## Application overview

| Workflow | Package | LLM? | Parallel branches | Join node |
|----------|---------|------|-------------------|-----------|
| Employee analytics | `workflow.employee` | No | yearly salary, bonus, project status | `summary` |
| Essay review | `workflow.essay` | Yes | language, analysis, clarity | `final_evaluation` |

### Request flow

1. `POST /api/workflows/employee` or `/essay` with JSON body.
2. `ParallelWorkflowService` seeds initial state.
3. `GraphInvoker` runs `invokeSync` on the compiled graph.
4. Response DTO returns merged fields after the join node completes.

The UI at `GET /` calls the same endpoints.

---

## Workflow 1 — Employee analytics

**Graph**

```text
START ──┬── calculate_yearly_salary ──┐
        ├── calculate_bonus ──────────┼──► summary ──► END
        └── project_evaluation ───────┘
```

**Input (API)**

| Field | Meaning |
|-------|---------|
| `employeeName` | Display name in summary |
| `monthlySalary` | Base pay per month |
| `workingDays` | Collected for completeness (not used in current formulas) |
| `completedProjects` | Drives project status |

**Branch logic**

| Node | Output field | Rule |
|------|--------------|------|
| `calculate_yearly_salary` | `yearly_salary` | `monthly_salary × 12` |
| `calculate_bonus` | `bonus_amount` | `monthly_salary × 2` |
| `project_evaluation` | `project_status` | `Excellent` if `completed_projects ≥ 5`, else `Average` |

**Join — `summary`**

Builds one sentence from name, yearly salary, bonus, and project status.

**API**

```http
POST /api/workflows/employee
Content-Type: application/json

{
  "employeeName": "Bappy",
  "monthlySalary": 50000,
  "workingDays": 220,
  "completedProjects": 7
}
```

**Example response**

```json
{
  "employeeName": "Bappy",
  "monthlySalary": 50000,
  "workingDays": 220,
  "completedProjects": 7,
  "yearlySalary": 600000,
  "bonusAmount": 100000,
  "projectStatus": "Excellent",
  "summary": "Employee Bappy has a yearly salary of 600000 and a bonus of 100000. Project status is Excellent."
}
```

---

## Workflow 2 — Essay review

**Graph**

```text
START ──┬── evaluate_language ──┐
        ├── evaluate_analysis ──┼──► final_evaluation ──► END
        └── evaluate_thought ───┘
```

**Input:** `essay` — full text to review.

**Parallel critics** (each returns feedback + one score 0–10)

| Node | Focus | State keys updated |
|------|--------|-------------------|
| `evaluate_language` | Language quality | `language_feedback`, appends to `individual_scores` |
| `evaluate_analysis` | Depth of analysis | `analysis_feedback`, appends score |
| `evaluate_thought` | Clarity of thought | `clarity_feedback`, appends score |

`individual_scores` uses an **appender** channel so three parallel writes become one list (e.g. `[8, 7, 9]`).

**Join — `final_evaluation`**

1. Calls the LLM to produce `overall_feedback` from the three feedback strings.
2. Sets `avg_score` to the arithmetic mean of `individual_scores`.

**API**

```http
POST /api/workflows/essay
Content-Type: application/json

{ "essay": "Your essay text here..." }
```

**Response fields**

| Field | Meaning |
|-------|---------|
| `languageFeedback`, `analysisFeedback`, `clarityFeedback` | Per-dimension critic text |
| `individualScores` | Three integers from parallel branches |
| `avgScore` | Mean of those scores |
| `overallFeedback` | Summarized narrative |

---

## Configuration

| Setting | Default | Effect |
|---------|---------|--------|
| `server.port` | `8083` | HTTP port |
| `app.llm.mock` | `true` | Mock essay critics (employee workflow unchanged) |
| `langchain4j.open-ai.chat-model.*` | from env | Live model when mock is off |

**Mock mode:** Employee workflow always uses Java math; essay uses fixed scores (8, 7, 9) and stub feedback—no API key.

**Live OpenAI:** Set `OPENAI_API_KEY`, `LLM_MOCK=false`, and optionally `SPRING_PROFILES_ACTIVE=development`. See `env.example`.

---

## Run and test

```bash
mvn spring-boot:run
```

| Resource | URL |
|----------|-----|
| Web UI | http://localhost:8083/ |
| Employee API | `POST /api/workflows/employee` |
| Essay API | `POST /api/workflows/essay` |
| Health | http://localhost:8083/actuator/health |

```bash
mvn test
```

Tests use `app.llm.mock=true`.

---

## Project layout (main code)

| Area | Responsibility |
|------|----------------|
| `workflow/employee/*` | Parallel salary / bonus / project + summary |
| `workflow/essay/*` | Parallel LLM critics + final merge |
| `workflow/GraphInvoker.java` | Shared graph invocation |
| `workflow/ParallelWorkflowService.java` | Service layer |
| `llm/EssayLlmClient.java` | Essay LLM abstraction |
| `api/ParallelWorkflowController.java` | REST |

Study guide and exercises: [LEARNING.md](LEARNING.md).

---

## Related applications in this repository

| Application | Port | Pattern |
|-------------|------|---------|
| **parallel-workflow** (this app) | 8083 | Fan-out + join |
| **sequential-workflow** | 8082 | Linear chains |
| **iterative-workflow** | 8081 | Evaluate / optimize loop |
| **travel-agent** | 8080 | Human-in-the-loop; internal `CompletableFuture` in one node |