# iterative-workflow

**Social post refinement** — generate a draft, evaluate with a critic LLM, optimize from feedback, and repeat until approved or max iterations.

| | |
|---|---|
| **Port** | `8080` (`server.port` in `application.yml`) |
| **Pattern** | Iterative loop + conditional edges |
| **API** | `POST /api/posts/run` |
| **UI** | http://localhost:8080/ |
| **Stack** | Spring Boot · LangGraph4j · LangChain4j |

> **One app at a time:** workflow demos and `travel-agent` all default to **8080**. Stop other apps on that port before `mvn spring-boot:run` here.

---

## 1. What you learn here

A single LLM call is fast; **quality loops** add a writer and a critic:

1. **Generate** — first draft for a topic.
2. **Evaluate** — verdict `APPROVED` or `NEEDS_IMPROVEMENT` plus feedback.
3. **Optimize** — rewrite using feedback, then evaluate again.

LangGraph4j expresses the loop as `evaluate → (optimize → evaluate)*` with a router that picks **END** or **optimize**.

---

## 2. Graph

```text
START → generate → evaluate ─┬→ END
                              └→ optimize → evaluate  (repeat)
```

| Node | Role |
|------|------|
| `generate` | First draft → `postHistory` |
| `evaluate` | Critic JSON → `evaluation`, `feedback`, histories |
| `optimize` | Revised draft → `postHistory`, bumps `iteration` |

### When the loop stops

| Condition | Effect |
|-----------|--------|
| `iteration >= maxIteration` | Stop with last draft |
| `APPROVED` and `maxIteration <= 1` | Stop immediately |
| `APPROVED` and `maxIteration > 1` | Stop only if `postHistory` has **≥ 2** entries (at least one optimize pass) |

---

## 3. Run path (matches the UI)

| UI section | Source in JSON |
|------------|----------------|
| **Final post** | `finalPost` |
| **Meta** | `evaluation`, `iteration`, `maxIteration`, evaluate pass count |
| **Round-by-round table** | `postHistory`, `feedbackHistory`, `evaluationHistory` aligned by row |

Each **round** is one evaluate (and optionally optimize before the next). You see which draft was judged, the critic verdict, and the feedback that drove the next rewrite.

---

## 4. API

### Request

```http
POST /api/posts/run
Content-Type: application/json

{
  "topic": "agentic AI",
  "maxIteration": 5
}
```

### Response fields

| Field | Description |
|-------|-------------|
| `runId` | Graph thread id for this run |
| `topic` | Input topic |
| `finalPost` | Last draft in `postHistory` |
| `evaluation` | Latest critic verdict |
| `feedback` | Latest critic feedback text |
| `iteration` / `maxIteration` | Progress vs cap |
| `postHistory` | Every draft version |
| `feedbackHistory` | Feedback per evaluate step |
| `evaluationHistory` | `APPROVED` / `NEEDS_IMPROVEMENT` per evaluate step |

### Mock mode (default)

Typical path: draft v1 → `NEEDS_IMPROVEMENT` → optimize → draft v2 → `APPROVED`. No `OPENAI_API_KEY` required.

Use **max iterations ≥ 2** in the UI if you want the minimum-revision rule to force an optimize step before approve.

---

## 5. Configuration

| Setting | Default | Notes |
|---------|---------|--------|
| `server.port` | `8080` | Shared default across workflow demos |
| `app.llm.mock` | `true` | Fixed two-round demo |
| Live OpenAI | `LLM_MOCK=false` + `OPENAI_API_KEY` | Optional `SPRING_PROFILES_ACTIVE=development`, optional `OPENAI_MODEL` |

---

## 6. Run and test

```bash
cd iterative-workflow
mvn spring-boot:run
```

```bash
mvn test
```

---

## 7. Code map

| Area | Role |
|------|------|
| `workflow/PostWorkflowGraphFactory.java` | Loop + `routeEvaluation` |
| `workflow/PostWorkflowState.java` | Appender histories |
| `llm/PostLlmClient.java` | Generate / evaluate / optimize |
| `api/PostWorkflowController.java` | REST |

Details: [LEARNING.md](LEARNING.md).

---

## 8. Sibling workflow demos

| Application | Pattern |
|-------------|---------|
| sequential-workflow | Linear blog chain |
| **iterative-workflow** | Critic loop (this app) |
| parallel-workflow | Parallel critics → join |
| conditional-workflow | Moderation router |

Default port for each: **8080** — run one module at a time unless you change `server.port`.