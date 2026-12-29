# AI Research Assistant

Multi-module Spring Boot application for **research Q&A** over a pgvector knowledge base, using **LangGraph4j** (Researcher → Writer → Reviewer), **LangChain4j**, and an operator **web console**.

## Quick start

```bash
docker compose up -d                        # pgvector Postgres on localhost:5433
export OPENAI_API_KEY=sk-...
export SPRING_PROFILES_ACTIVE=development   # can auto-start compose Postgres if engine is up
mvn install -DskipTests
mvn -pl research-app spring-boot:run
```

With `development`, Spring can start **`docker-compose.yml`** for you (`DOCKER_COMPOSE_ENABLED`, default `true`). That file is **Postgres only** — same as before the optional app image work.

| URL | Purpose |
|-----|---------|
| http://localhost:8080/ | Operator console |
| http://localhost:8080/docs.html | Architecture & API summary |
| http://localhost:8080/swagger-ui.html | OpenAPI |
| http://localhost:8080/actuator/prometheus | Micrometer metrics (JVM, HTTP, etc.) |

### Metrics stack (Prometheus + Grafana)

With the app running on **8080** on your machine:

```bash
docker compose --profile observability up -d   # Postgres optional; adds Prometheus + Grafana
```

| URL | Purpose |
|-----|---------|
| http://localhost:9090 | Prometheus — scrapes `host.docker.internal:8080/actuator/prometheus` |
| http://localhost:3000 | Grafana — login `admin` / `admin`, Prometheus datasource pre-provisioned |

In Grafana: **Explore** → Prometheus → e.g. `http_server_requests_seconds_count`, `jvm_memory_used_bytes`.  
LLM cost/trace detail for the console: `GET /api/admin/costs` and `/api/admin/traces` (optional `X-API-Key`).

**Optional app image** (not wired into compose): `docker build -t research-app .` then run with `OPENAI_API_KEY` and `DB_URL=jdbc:postgresql://host.docker.internal:5433/research_db` (+ matching `DB_HOST` / `DB_*`).

**Runnable module:** `research-app` only (`scanBasePackages = com.hs.research`).

## Maven modules

| Module | Responsibility |
|--------|----------------|
| `research-app` | REST API, Spring config, static UI |
| `research-agents` | LangGraph4j graph, agents, document ingestion |
| `research-rag` | Hybrid RAG (BM25 + vector + rerank), chunking, index health |
| `research-workflow` | JPA workflow runs and audit (same graph as `/api/research`) |
| `research-safety` | Input/output guardrails (moderation, injection, PII) |
| `research-eval` | Single-question RAG scoring with [Dokimos](https://dokimos.dev/) |
| `research-infra` | Semantic cache, query complexity metadata |
| `research-common` | DTOs, errors, cost and trace helpers |

## Research pipeline

`POST /api/research/runs` (or with-document upload) runs:

1. Input guardrails  
2. Optional semantic cache (`app.cache.enabled`; use `skipCache: true` in the UI after new uploads)  
3. **LangGraph4j** — Researcher (hybrid RAG) → Writer → Reviewer, then as needed:
   - **Revision loop** — edit report text only (up to 2 cycles)  
   - **Corrective RAG** — reformulate query, re-retrieve from pgvector, rewrite draft  
   - **HITL** — interrupt for operator approve/reject; reject triggers corrective RAG again  
4. Output guardrails, optional Dokimos eval on the result, cache store on success  

**Workflow** mode (`POST /api/workflow/runs`) runs the same graph with Postgres audit and LangGraph checkpoints (`workflow-{id}`) so you can resume after a crash or complete HITL via `/api/approvals/{id}/decide`.

With **`app.rag.strict-knowledge-base-only: true`** (default), answers use only retrieved chunks; empty retrieval → `NO_DATA`.

- **SSE streaming:** `GET /api/research/runs/{runId}/events` (phase + LangGraph node events)  
- **Workflow graph chat:** `POST /api/conversation/workflow/{workflowId}` with `{ "message": "…" }`  

Full narrative (console, loops, config): **[docs.html](research-app/src/main/resources/static/docs.html)** after starting the app.

## REST API (active)

| Area | Endpoints |
|------|-----------|
| Research | `POST /api/research/runs`, `GET /api/research/runs/{runId}`, `GET /api/research/runs/{runId}/events`, `POST /api/research/with-document` |
| Knowledge | `POST /api/documents/upload`, `POST /api/documents/ingest-text` |
| Workflow / HITL | `POST /api/workflow/runs`, `POST /api/workflow/{id}/resume-run`, `GET /api/workflow/{id}/audit`, `GET|POST /api/approvals/*` |
| Evaluation | `POST /api/eval/run` |
| Conversation | `POST /api/conversation` (follow-up chat with memory) |
| Ops | `GET /actuator/health`, `/actuator/prometheus`; with `X-API-Key`: `/api/admin/costs`, `/cache/stats`, `/traces` |

Details: [docs.html](research-app/src/main/resources/static/docs.html).

## Configuration

| | |
|--|--|
| Profiles | **`application.yml`** (default / prod). **`application-development.yml`** when `SPRING_PROFILES_ACTIVE=development`. |
| Secrets | `OPENAI_API_KEY`, `DB_*`, optional `API_KEY` for `/api/admin/*` |
| RAG strict mode | `app.rag.strict-knowledge-base-only`, `min-rerank-score`, `max-correction-cycles` |
| HITL | `app.hitl.review-score-threshold`, `app.hitl.force-pause` (dev: often `true`) |
| Checkpoints | `app.langgraph.checkpoint.enabled` — required for workflow resume + HITL graph resume |
| Database schema | Flyway `classpath:db/migration` — app tables (`workflow_*`, `human_approval_*`, `research_embeddings`, `semantic_cache`); LangGraph data in `research_graph_*` (compatibility views `lg4j*` for the saver library) |
| Cache | `app.cache.enabled` — `false` in prod YAML, `true` in development |

## Example

```bash
curl -s -X POST http://localhost:8080/api/research/runs \
  -H "Content-Type: application/json" \
  -d '{"question":"What is retrieval-augmented generation?","skipCache":true}'
# poll GET /api/research/runs/{runId}
```

## Production notes

- Set **`API_KEY`** — all `/api/*` routes require `X-API-Key` (console Settings; SSE uses `?apiKey=`). `/actuator/health` stays public for probes.  
- Set strong **`DB_*`**; async run status is stored in **`research_async_runs`** (Flyway V3) so poll/resume survives restarts and works across instances (SSE subscribers remain per instance).  
- HITL requests persist via **`human_approval_requests`** when the JDBC store is active.  
- **Observability:** scrape `/actuator/prometheus` (Micrometer); use `docker compose --profile observability` for Prometheus + Grafana. In-app LLM costs/traces: `/api/admin/*`. Optional Langfuse via OTLP in `application.yml`.  
- Optional Langfuse: `LANGFUSE_ENABLED`, keys, and OTLP endpoint (see `application.yml` telemetry section).