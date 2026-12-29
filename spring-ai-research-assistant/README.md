# AI Research Assistant

Multi-module Spring Boot application for **research Q&A** over a pgvector knowledge base, using **LangGraph4j** (Researcher → Writer → Reviewer), **LangChain4j**, and an operator **web console**.

## Quick start

```bash
docker compose up -d                        # Postgres + Prometheus + Grafana (db-only: postgres-research)
export OPENAI_API_KEY=sk-...
export SPRING_PROFILES_ACTIVE=development   # can auto-start compose Postgres if engine is up
mvn install -DskipTests
mvn -pl research-app spring-boot:run
```

With `development`, Spring can start **`docker-compose.yml`** for you (`DOCKER_COMPOSE_ENABLED`, default `true`) when the Docker engine is up. That file defines **Postgres, Prometheus, and Grafana** (same services as `docker compose up -d`).

| URL | Purpose |
|-----|---------|
| http://localhost:8080/ | Operator console |
| http://localhost:8080/docs.html | Architecture & API summary |
| http://localhost:8080/swagger-ui.html | OpenAPI (development profile only) |
| http://localhost:8080/actuator/prometheus | Micrometer metrics (JVM, HTTP, `gen_ai_*`, etc.) |

### Metrics stack (Prometheus + Grafana)

With the app on **8080**:

```bash
docker compose up -d   # Postgres + Prometheus + Grafana
```

| URL | Purpose |
|-----|---------|
| http://localhost:9090 | Prometheus — scrapes host app on :8080 (`observability/prometheus.yml`) |
| http://localhost:3000 | Grafana — `admin` / `admin` |

Run the app with **`SPRING_PROFILES_ACTIVE=development`** so it listens on **`0.0.0.0:8080`** (required for Prometheus in Docker to reach the host). Edit the scrape `targets` in `observability/prometheus.yml` if needed (e.g. Rancher Desktop: `host.rancher-desktop.internal:8080`; Docker Desktop: `host.docker.internal:8080`).

Grafana ships with the **Prometheus** datasource only; build dashboards in the UI.  
LLM **USD** cost and call traces (not in Prometheus): `GET /api/admin/costs`, `/api/admin/traces`.

### Regression questions (golden eval)

1. Ingest `research-app/src/main/resources/fixtures/aurora-research-platform-kb.txt`.
2. `GET /api/eval/golden-questions` — JSON suite for manual or scripted runs.
3. Per question: `POST /api/research/runs` with `skipCache: true`, or `POST /api/eval/run` for Dokimos-only scoring.

See also `fixtures/kb-test-questions.txt` for scenario notes.

**Runnable module:** `research-app` only (`scanBasePackages = com.hs.research`).

## Maven modules

| Module | Responsibility |
|--------|----------------|
| `research-app` | REST API, Spring config, static UI |
| `research-agents` | LangGraph4j graph, agents, document ingestion |
| `research-rag` | Hybrid RAG (BM25 + vector + rerank), chunking, pgvector ingest |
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
| Evaluation | `GET /api/eval/golden-questions`, `POST /api/eval/run` |
| Conversation | `POST /api/conversation` (follow-up chat with memory) |
| Ops | `GET /actuator/health`, `/actuator/prometheus`; `GET /api/admin/costs`, `/api/admin/cache/stats`, `/api/admin/traces` |
| Console hints | `GET /api/app/ui-hints` |

Details: [docs.html](research-app/src/main/resources/static/docs.html).

## Configuration

| | |
|--|--|
| Profiles | **`application.yml`** (default / prod). **`application-development.yml`** when `SPRING_PROFILES_ACTIVE=development`. |
| Secrets | `OPENAI_API_KEY`; `DB_*` required in default profile (dev defaults: `localhost:5432`, user `postgres`); optional `API_KEY` — when set, **all** `/api/*` require `X-API-Key` (SSE: `?apiKey=`) |
| Local Docker | `DOCKER_COMPOSE_ENABLED` (dev default `true`) — Boot may start `docker-compose.yml` |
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
- **Observability:** `docker compose up -d` → Prometheus (:9090) + Grafana (:3000); scrape `/actuator/prometheus`. In-app LLM USD/traces: `/api/admin/*` (in-memory, not Prometheus).  
### Langfuse traces (development)

**`SPRING_PROFILES_ACTIVE=development`** turns OTLP export **on** (`LANGFUSE_ENABLED` defaults to `true`). Set env vars from the Langfuse project screen (`langfuse.env.example`):

```bash
export LANGFUSE_SECRET_KEY=sk-lf-...
export LANGFUSE_PUBLIC_KEY=pk-lf-...    # not used for OTLP; optional
export LANGFUSE_BASE_URL=https://cloud.langfuse.com
export LANGFUSE_PROJECT_ID=...        # Settings → Project ID
export OPENAI_API_KEY=sk-...
export SPRING_PROFILES_ACTIVE=development
mvn -pl research-app spring-boot:run
```

OTLP endpoint: `{LANGFUSE_BASE_URL}/api/public/otel/v1/traces` unless `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` is set.

**HTTP 401** almost always means missing/wrong `LANGFUSE_PROJECT_ID`, wrong data region (`LANGFUSE_BASE_URL` must match the host shown in Langfuse UI — US projects use `https://us.cloud.langfuse.com`), or using `pk-lf-` instead of `sk-lf-` for `LANGFUSE_SECRET_KEY`.

Run a research job → Langfuse **Tracing** → `research.execute` and `gen_ai.*` spans. **`LANGFUSE_ENABLED=false`** to disable.

**Self-hosted Langfuse** is not in this repo’s `docker-compose.yml` (it needs its own stack and collides with Grafana on port 3000). Use [Langfuse’s official docker compose](https://langfuse.com/self-hosting/deployment/docker-compose) in a separate folder, map UI to another port if needed, then set `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` and API keys on the app.