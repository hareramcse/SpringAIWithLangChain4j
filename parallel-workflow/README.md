# parallel-workflow

A Spring Boot application on port **8083** that demonstrates **parallel** LangGraph4j execution for one use case: **multi-criteria essay review**. Three independent critics score the same essay at the same time; a final node merges feedback and computes an average score.

**Stack:** Spring Boot · LangGraph4j (`ParallelNode`) · LangChain4j

---

## The use case: parallel rubrics

Grading an essay on language, analysis, and clarity could be done in one giant prompt, but that blends criteria and is hard to debug. Treating each rubric as its **own node** has advantages:

- Critics do not block each other—they run concurrently after **START**.
- Each branch writes **different state keys** (and appends one score to a shared list).
- A **join** node runs only after all branches finish, then synthesizes an overall summary.

This matches how human panels often work: independent scores first, then a chair summarizes.

---

## Graph

```text
        ┌── evaluate_language ──┐
START ──┼── evaluate_analysis ──┼──► final_evaluation ──► END
        └── evaluate_thought ───┘
```

| Phase | Nodes | What happens |
|-------|--------|----------------|
| Fan-out | `evaluate_language`, `evaluate_analysis`, `evaluate_thought` | Each calls the LLM with a rubric-specific prompt; returns feedback + one integer score |
| Merge scores | (channel reducer) | `individual_scores` uses an **appender** list—three parallel writes become `[8, 7, 9]` etc. |
| Join | `final_evaluation` | Summarizes the three feedback strings; sets `avg_score` |

LangGraph4j builds a `ParallelNode` when multiple `addEdge(START, …)` targets exist; every branch must share the **same** next node (`final_evaluation`).

---

## State and API

**Request**

```http
POST /api/essay/run
Content-Type: application/json

{ "essay": "Your essay text…" }
```

**Response**

| Field | Meaning |
|-------|---------|
| `languageFeedback`, `analysisFeedback`, `clarityFeedback` | Per-rubric narrative feedback |
| `individualScores` | Three scores (0–10), order reflects merge not rubric order |
| `avgScore` | Mean of `individualScores` |
| `overallFeedback` | LLM summary across the three critiques |

**Mock mode (default)** uses fixed scores 8, 7, 9 and stub feedback. **Live OpenAI** requires `OPENAI_API_KEY` and `LLM_MOCK=false` (`env.example`).

---

## Compared to “parallel in one method”

You could run three `CompletableFuture` calls inside a single service method. The graph version keeps **rubric boundaries** visible and uses the same parallel/join semantics as larger orchestrations. See **travel-agent** (8080) for an alternative pattern: parallel I/O inside one node instead of graph fan-out.

---

## Run and test

```bash
mvn spring-boot:run
```

| Resource | URL |
|----------|-----|
| UI | http://localhost:8083/ |
| API | `POST /api/essay/run` |

```bash
mvn test
```

Details: [LEARNING.md](LEARNING.md).