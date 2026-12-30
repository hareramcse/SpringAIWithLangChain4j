# iterative-workflow (Java)

Spring Boot port of the Python lab  
`AIWorkbench/agentic-ai/iterative-workflow` (`8_Iterative_Workflows.ipynb`).

**Stack:** LangGraph4j (loop + conditional edges) · LangChain4j (generate / evaluate / optimize)

## What “iterative workflow” means

Instead of asking the LLM once and accepting the first answer, the app runs a **small loop**:

1. **Generate** — write a first draft (e.g. a short social post).
2. **Evaluate** — a second LLM pass acts as a critic (`APPROVED` or `NEEDS_IMPROVEMENT` + feedback).
3. If improvement is needed and you have not hit **max iterations** → **Optimize** — rewrite using the feedback, then **evaluate** again.

LangGraph4j wires this as a graph: `generate → evaluate → (optimize → evaluate)* → done`.

That pattern is useful whenever quality matters more than speed: copy, summaries, code snippets, specs—anything you can **score** and **revise** in a loop.

### Example (topic: `agentic AI`, max iterations: 5)

| Round | What happened | Verdict (example) |
|-------|----------------|---------------------|
| 1 | Model writes draft v1 | `NEEDS_IMPROVEMENT` — “punchline too weak” |
| 2 | Optimizer rewrites using feedback | `APPROVED` — good enough → **stop** |

If the critic never approves, the loop stops when **iteration ≥ maxIteration**; the API still returns the last draft and full histories.

When **max iterations &gt; 1**, the graph **must run at least one optimize step** (draft v1 → feedback → draft v2) before it can end on `APPROVED`, so you always see critic feedback acted on—not an instant pass on the first draft.

The response includes **`postHistory`**, **`feedbackHistory`**, and **`evaluationHistory`** so you can see every draft and every critic verdict (the UI shows them in a round-by-round table).

## Run

```bash
mvn spring-boot:run
```

- http://localhost:8081/ — UI  
- `POST /api/posts/run` — `{ "topic": "agentic AI", "maxIteration": 5 }`

**Mock mode (default):** no API key; a fixed two-round demo (reject v1, approve after optimize).  
**Live OpenAI:** `SPRING_PROFILES_ACTIVE=development`, `OPENAI_API_KEY` and `LLM_MOCK=false` in `.env` (see `env.example`).

More detail: [LEARNING.md](LEARNING.md)