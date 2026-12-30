# sequential-workflow

**Blog prompt chaining** — two LLM nodes in a fixed order, shared graph state, no branches and no loops.

| | |
|---|---|
| **Port** | `8080` (`server.port` in `application.yml`) |
| **Pattern** | Sequential (linear) |
| **API** | `POST /api/blog/run` |
| **UI** | http://localhost:8080/ |
| **Stack** | Spring Boot · LangGraph4j · LangChain4j |

> **One app at a time:** `sequential-workflow`, `iterative-workflow`, `parallel-workflow`, `conditional-workflow`, and `travel-agent` all default to port **8080**. Stop the other process before starting this module, or set `server.port` (or `SERVER_PORT`) to run multiple demos side by side.

---

## 1. What you learn here

Long-form text is easier to control when you **split prompts**:

1. **Outline** — structure and section plan for a title.
2. **Draft** — full article conditioned on that outline.

This project wires those steps as a LangGraph4j graph so state (`title` → `outline` → `content`) and node names stay explicit. That is the baseline pattern before parallel fan-out, conditional routing, or critique loops in the other demos.

---

## 2. Graph

```text
START → create_outline → create_blog → END
```

| Step | Node | Input (state) | Output (state) |
|------|------|----------------|----------------|
| 1 | `create_outline` | `title` | `outline` |
| 2 | `create_blog` | `title`, `outline` | `content` |

Execution is strictly one-after-another: step 2 never runs until step 1 completes.

---

## 3. Run path (matches the UI)

After you click **Run workflow**, the UI shows:

| UI section | Meaning |
|------------|---------|
| **Final outcome** | `content` — the blog draft from step 2 |
| **Meta** | Title used and that two sequential nodes ran |
| **How we got here** | Table built from `steps[]` (see below) |

**Timeline rows (API `steps`)**

| Step | Phase | Node | What happened |
|------|--------|------|----------------|
| 1 | sequential | `create_outline` | LLM (or mock) returns outline for the title |
| 2 | sequential | `create_blog` | LLM uses title + outline to produce `content` |

---

## 4. API

### Request

```http
POST /api/blog/run
Content-Type: application/json

{ "title": "The future of agentic AI" }
```

### Response fields

| Field | Description |
|-------|-------------|
| `title` | Echo of request |
| `outline` | After step 1 |
| `content` | After step 2 — **final deliverable** |
| `steps` | `{ step, phase, graphNode, title, detail }[]` for the UI table |

### Example response (mock mode)

```json
{
  "title": "Agentic AI",
  "outline": "1. Introduction — Agentic AI\n2. Key trends\n...",
  "content": "# Agentic AI\n\n(Mock blog...)",
  "steps": [
    { "step": 1, "phase": "sequential", "graphNode": "create_outline", "title": "Create outline", "detail": "..." },
    { "step": 2, "phase": "sequential", "graphNode": "create_blog", "title": "Write blog", "detail": "..." }
  ]
}
```

---

## 5. Configuration

| Setting | Default | Notes |
|---------|---------|--------|
| `server.port` | `8080` | Shared default across workflow demos |
| `app.llm.mock` | `true` | Stub outline + blog; no API key |
| Live OpenAI | `LLM_MOCK=false` + `OPENAI_API_KEY` | Optional `SPRING_PROFILES_ACTIVE=development`, optional `OPENAI_MODEL` |

---

## 6. Run and test

```bash
cd sequential-workflow
mvn spring-boot:run
```

Health: http://localhost:8080/actuator/health

```bash
mvn test
```

Tests force `app.llm.mock=true`.

---

## 7. Code map

| Area | Role |
|------|------|
| `workflow/blog/BlogGraphFactory.java` | Graph definition |
| `workflow/blog/BlogState.java` | State schema |
| `workflow/SequentialWorkflowService.java` | Invoke graph + build `steps` |
| `llm/SequentialLlmClient.java` | Mock / OpenAI |
| `api/SequentialWorkflowController.java` | REST |

Deeper notes: [LEARNING.md](LEARNING.md).

---

## 8. Sibling workflow demos

| Application | Pattern |
|-------------|---------|
| **sequential-workflow** | Linear chain (this app) |
| iterative-workflow | Critic loop until approve |
| parallel-workflow | 3 critics at once → join |
| conditional-workflow | Classify → one of 3 branches |
| travel-agent | Human-in-the-loop travel booking |

Each module uses port **8080** by default — switch apps, do not run two on the same port without changing config.