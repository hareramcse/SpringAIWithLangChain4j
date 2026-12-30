# iterative-workflow

A Spring Boot application on port **8081** with a single workflow: **iterative social-post refinement**. Given a topic, the system drafts a short post, has a separate LLM act as critic, and—when needed—rewrites using feedback until the critic approves or a maximum iteration count is reached.

**Stack:** Spring Boot · LangGraph4j (conditional loop) · LangChain4j

---

## The use case: generate, evaluate, optimize

One-shot generation is fast but inconsistent. When quality matters (marketing copy, announcements, summaries), teams often use a **writer / critic** loop:

1. **Generate** — produce draft v1 for the topic.
2. **Evaluate** — second model pass returns `APPROVED` or `NEEDS_IMPROVEMENT` plus feedback.
3. **Optimize** — if improvement is required and budget remains, rewrite using feedback and **evaluate** again.

LangGraph4j models that as a graph with a conditional edge from `evaluate` either to **END** or to `optimize` (then back to `evaluate`).

---

## Graph

```text
START → generate → evaluate ─┬→ END
                              └→ optimize → evaluate (repeat)
```

| Node | Responsibility |
|------|----------------|
| `generate` | First draft; appends to `postHistory` |
| `evaluate` | Structured verdict + feedback; appends to `feedbackHistory` and `evaluationHistory` |
| `optimize` | New draft from topic + latest post + feedback; increments `iteration` |

**Stopping rules**

- Stop when `iteration >= maxIteration` (last draft is still returned).
- Stop on `APPROVED` when allowed. If `maxIteration > 1`, approval only ends the run after **at least two** posts exist—so you always see feedback applied once, not an instant pass on draft v1.

---

## State highlights

| Field | Purpose |
|-------|---------|
| `topic`, `maxIteration`, `iteration` | Inputs and progress |
| `postHistory` | Every draft version |
| `feedbackHistory` | Critic text per evaluate step |
| `evaluationHistory` | `APPROVED` / `NEEDS_IMPROVEMENT` per evaluate step |
| `finalPost` (in API) | Last entry in `postHistory` |

Appender channels preserve full audit trails for the UI table.

---

## API

```http
POST /api/posts/run
Content-Type: application/json

{
  "topic": "agentic AI",
  "maxIteration": 5
}
```

**Typical mock run** (`app.llm.mock=true`, default): draft v1 → `NEEDS_IMPROVEMENT` → optimized v2 → `APPROVED`.

**Live OpenAI:** `OPENAI_API_KEY`, `LLM_MOCK=false`, profile `development` — see `env.example`.

Use **max iterations ≥ 2** in the UI if you want to observe the optimize path under the minimum-revision rule.

---

## Run and test

```bash
mvn spring-boot:run
```

| Resource | URL |
|----------|-----|
| UI | http://localhost:8081/ |
| API | `POST /api/posts/run` |

```bash
mvn test
```

Details: [LEARNING.md](LEARNING.md).

---

## How this differs from the other workflow demos

| App | Port | Idea |
|-----|------|------|
| **iterative-workflow** | 8081 | Quality loop with critic |
| sequential-workflow | 8082 | Two-step blog chain, no loop |
| parallel-workflow | 8083 | Three critics at once |
| conditional-workflow | 8084 | Publish vs queue vs reject |