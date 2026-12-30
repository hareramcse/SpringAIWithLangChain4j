# sequential-workflow (Java)

Spring Boot port of the Python labs in  
`AIWorkbench/agentic-ai/sequentical-workflow` (three notebooks, **linear** graphs only).

| Notebook | Java package |
|----------|----------------|
| `1_temrature-conversion-workflow.ipynb` | `workflow.temperature` |
| `2_Simple_QA_LLM_Workflow.ipynb` | `workflow.qa` |
| `3_Prompt_Chaining_Workflow.ipynb` | `workflow.blog` |

**Stack:** LangGraph4j (sequential edges only) · LangChain4j (QA + blog nodes)

## What “sequential workflow” means

A **sequential** workflow always moves forward: **START → node → (next node) → END**. There are no conditional branches and no edges that loop back to an earlier node.

That is the simplest LangGraph shape. It is a good fit when:

- Steps have a fixed order (convert, then label; outline, then write).
- You do not need a critic loop ([iterative-workflow](../iterative-workflow/) on port **8081**).
- You do not need a person to approve midway ([travel-agent](../travel-agent/) on port **8080**).

LangGraph4j still helps: **shared state**, named nodes, and the same compile/invoke model as bigger graphs—without the extra routing logic.

### 1. Temperature conversion (no LLM)

Pure Java nodes—same idea as notebook 1.

```text
START → convert_temp → label_weather → END
```

| Step | What it does |
|------|----------------|
| `convert_temp` | Reads `temp_celsius`, writes `temp_fahrenheit` (°F = °C × 9/5 + 32, rounded) |
| `label_weather` | Reads Fahrenheit, writes `weather_status` (`Cold` / `Mild` / `Hot` / `Extreme Heat`) |

**Example** (`POST /api/workflows/temperature`, `{ "tempCelsius": 25 }`):

| Field | Value |
|-------|--------|
| `tempCelsius` | 25 |
| `tempFahrenheit` | 77 |
| `weatherStatus` | `Hot` (Python thresholds: &lt; 50 Cold, &lt; 77 Mild, &lt; 95 Hot, else Extreme Heat) |

### 2. Simple QA (one LLM node)

Single LLM call in the graph—notebook 2.

```text
START → llm_qa → END
```

| State key | Role |
|-----------|------|
| `question` | Input |
| `answer` | Output from the model |

**Example** (`POST /api/workflows/qa`, `{ "question": "Who created Python?" }`):

| Step | What happened |
|------|----------------|
| 1 | Graph loads `question` into state |
| 2 | `llm_qa` calls LangChain4j (or mock) → sets `answer` |
| 3 | Response returns `question` + `answer` (UI shows the answer) |

### 3. Prompt chaining (two LLM nodes in order)

The second prompt **depends on the first**—notebook 3. No hand-written “pass outline string to next call” in the REST layer; the graph carries state.

```text
START → create_outline → create_blog → END
```

| Step | Node | State after step |
|------|------|-------------------|
| 1 | `create_outline` | `title` (input), `outline` |
| 2 | `create_blog` | `content` (uses `title` + `outline`) |

**Example** (`POST /api/workflows/blog`, `{ "title": "The future of agentic AI" }`):

| Phase | Output (shape) |
|-------|----------------|
| Outline pass | Numbered sections (introduction, trends, challenges, outlook) |
| Blog pass | Full draft text built from that outline |

The API returns **`title`**, **`outline`**, and **`content`** so you can see both LLM stages. The UI prints outline and blog in one result block.

## How this repo’s demos compare

| Module | Port | Pattern |
|--------|------|---------|
| **sequential-workflow** (this app) | 8082 | Fixed forward path, 1–3 nodes |
| **iterative-workflow** | 8081 | `generate → evaluate → (optimize → evaluate)*` |
| **travel-agent** | 8080 | Interrupts + `POST …/step` for human approval |

## Run

```bash
mvn spring-boot:run
```

- http://localhost:8082/ — UI with three sections (temperature, QA, blog)
- `POST /api/workflows/temperature` — `{ "tempCelsius": 25 }`
- `POST /api/workflows/qa` — `{ "question": "Who created Python?" }`
- `POST /api/workflows/blog` — `{ "title": "Agentic AI" }`

**Mock mode (default):** no API key; correct temperature math and deterministic stub text for QA/blog (`app.llm.mock=true` in `application.yml`).  
**Live OpenAI:** `SPRING_PROFILES_ACTIVE=development`, `OPENAI_API_KEY` and `LLM_MOCK=false` in `.env` (see `env.example`).

More detail (code map, thresholds): [LEARNING.md](LEARNING.md)