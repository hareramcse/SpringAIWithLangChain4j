# parallel-workflow

**Essay review** — three rubric critics run in parallel, then one join node summarizes feedback and computes the average score.

| | |
|---|---|
| **Port** | `8080` (`server.port` in `application.yml`) |
| **Pattern** | Parallel fan-out + join |
| **API** | `POST /api/essay/run` |
| **UI** | http://localhost:8080/ |
| **Stack** | Spring Boot · LangGraph4j (`ParallelNode`) · LangChain4j |

> **One app at a time:** all workflow modules default to **8080**. Stop other apps on that port before starting this one.

---

## 1. What you learn here

Multiple **independent scores** (language, analysis, clarity) can run at the same time:

- LangGraph4j: several `addEdge(START, …)` targets compile to one **parallel** wave.
- Each branch writes its own feedback and score fields.
- All branches must share the **same** next node — here `final_evaluation` — before **END**.

Contrast with cramming three rubrics into one prompt, or with **sequential-workflow** where steps never overlap in time.

---

## 2. Graph

```text
        ┌── evaluate_language ──┐
START ──┼── evaluate_analysis ──┼──► final_evaluation ──► END
        └── evaluate_thought ───┘
```

| Wave | Nodes | State updated |
|------|--------|----------------|
| Parallel | `evaluate_language`, `evaluate_analysis`, `evaluate_thought` | Per-rubric feedback + `language_score`, `analysis_score`, `clarity_score` |
| Join | `final_evaluation` | `overall_feedback`, `avg_score` |

---

## 3. Run path (matches the UI)

| UI section | Meaning |
|------------|---------|
| **Final outcome** | `overallFeedback` — synthesized summary |
| **Meta** | `avgScore` and per-rubric scores |
| **How we got here** | `steps[]` table |

**Timeline rows (API `steps`)**

| Step | Phase | Node | Score | Meaning |
|------|--------|------|-------|---------|
| 1 | parallel | `evaluate_language` | 0–10 | Language quality feedback |
| 2 | parallel | `evaluate_analysis` | 0–10 | Depth of analysis |
| 3 | parallel | `evaluate_thought` | 0–10 | Clarity of thought |
| 4 | join | `final_evaluation` | — | Summary + average formula |

Steps 1–3 share the same graph wave (concurrent). Step 4 runs after all three complete.

---

## 4. API

### Request

```http
POST /api/essay/run
Content-Type: application/json

{ "essay": "Your essay text…" }
```

### Response fields

| Field | Description |
|-------|-------------|
| `essay` | Echo of input |
| `languageFeedback`, `analysisFeedback`, `clarityFeedback` | Per-rubric text |
| `languageScore`, `analysisScore`, `clarityScore` | Stable scores (not merge order) |
| `individualScores` | `[language, analysis, clarity]` |
| `avgScore` | Mean of the three scores |
| `overallFeedback` | Join-node summary |
| `steps` | UI timeline (see section 3) |

### Mock mode

Default scores **8, 7, 9** → average **8.0** with stub feedback. Live: set `OPENAI_API_KEY`, `LLM_MOCK=false`, and optionally `SPRING_PROFILES_ACTIVE=development`.

---

## 5. Configuration

| Setting | Default |
|---------|---------|
| `server.port` | `8080` |
| `app.llm.mock` | `true` |

---

## 6. Run and test

```bash
cd parallel-workflow
mvn spring-boot:run
```

```bash
mvn test
```

---

## 7. Code map

| Area | Role |
|------|------|
| `workflow/essay/EssayGraphFactory.java` | Parallel + join edges |
| `workflow/essay/EssayState.java` | Rubric fields + appender list |
| `workflow/ParallelWorkflowService.java` | Builds `steps` for UI |
| `llm/EssayLlmClient.java` | Rubric + summary prompts |

Details: [LEARNING.md](LEARNING.md).

---

## 8. Sibling workflow demos

| Application | Pattern |
|-------------|---------|
| sequential-workflow | Linear chain |
| iterative-workflow | Critic loop |
| **parallel-workflow** | Parallel + join (this app) |
| conditional-workflow | Router after classify |

Default port **8080** for each — only one running instance per port.