# AI Research Assistant

Multi-module Spring Boot application for **research Q&A** over a local knowledge base, using **LangGraph4j** multi-agent orchestration, **LangChain4j**, and **PostgreSQL + pgvector**.

## Quick start

```bash
docker compose up -d          # from repo root — Postgres + pgvector on port 5433
export OPENAI_API_KEY=sk-...
mvn install -DskipTests
mvn -pl research-app spring-boot:run
```

- **Console:** http://localhost:8080/
- **Documentation:** http://localhost:8080/docs.html
- **OpenAPI:** http://localhost:8080/swagger-ui.html

## Architecture

| Module | Role |
|--------|------|
| `research-app` | REST API, configuration, operator UI |
| `research-agents` | LangGraph4j graph + Researcher / Writer / Reviewer |
| `research-rag` | Hybrid RAG, ingestion, document versions |
| `research-workflow` | JPA workflow audit around the same pipeline |
| `research-safety` | Guardrails, audit |
| `research-eval` | Gold datasets, [Dokimos](https://dokimos.dev/) evaluators, regression, A/B tests |
| `research-infra` | Routing, semantic cache, constraints |
| `research-common` | DTOs, errors, observability |

## Research pipeline

`POST /api/research` → guardrails → cache → **LangGraph4j**: researcher (RAG) → writer → reviewer (revision loop, optional human approval).

## Production

Use `SPRING_PROFILES_ACTIVE=prod`, set `DB_*` and `API_KEY`, and protect public endpoints via your gateway or Spring Security. See [docs.html](research-app/src/main/resources/static/docs.html) for details.