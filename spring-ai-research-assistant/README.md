# AI Research Assistant

Multi-module Spring Boot application for **research Q&A** over a vector knowledge base, using **LangGraph4j** multi-agent orchestration, **LangChain4j**, **PostgreSQL + pgvector**, and an operator **web console**.

## Quick start

```bash
docker compose up -d          # from monorepo root — Postgres + pgvector on port 5433
export OPENAI_API_KEY=sk-...
mvn install -DskipTests
mvn -pl research-app spring-boot:run
```

| URL | Purpose |
|-----|---------|
| http://localhost:8080/ | Operator console (`static/index.html`, `js/console.js`) |
| http://localhost:8080/docs.html | In-app architecture & API notes |
| http://localhost:8080/swagger-ui.html | OpenAPI UI (`OpenApiConfig`) |

**Runnable module:** `research-app` only (`SpringAiResearchApplication`, `scanBasePackages = com.hs.spring_ai_research`).

---

## Maven modules

| Module | Responsibility | Main packages / entry types |
|--------|----------------|-----------------------------|
| `research-app` | HTTP API, Spring config, static UI, prod filter | `controller/*`, `application/ResearchExecutionService`, `config/*` |
| `research-agents` | LangGraph4j graph, agents, ingestion helpers, tools | `graph/ResearchPipelineGraphFactory`, `agent/*`, `service/DocumentIngestionService` |
| `research-rag` | Hybrid RAG, chunking, data pipeline | `rag/AdvancedRagService`, `data/DataPipelineService` |
| `research-workflow` | JPA workflow execution + audit (same pipeline as research) | `workflow/ResumableWorkflowService`, `WorkflowStateMachine` |
| `research-safety` | Guardrails, security audit, tenant hook | `guardrails/GuardrailChain`, `security/*` |
| `research-eval` | Dokimos evaluators, gold data, DX prompts, model strategy | `evaluation/*`, `dx/*`, `strategy/*` |
| `research-infra` | Semantic cache, routing, constraints, failure helpers | `cache/SemanticCacheService`, `routing/*`, `constraints/*`, `failure/*` |
| `research-common` | DTOs, exceptions, cost/trace | `dto/*`, `observability/CostTracker`, `observability/TraceInterceptor` |

---

## End-to-end research flow

Primary path for `POST /api/research` and `POST /api/research/with-document`:

```
Client → ResearchController
      → ResearchExecutionService
           1. GuardrailChain (input)
           2. SemanticCacheService (optional skip)
           3. ModelRouter (logged; agents use configured models)
           4. OrchestratorService → LangGraph4j graph
           5. GuardrailChain (output on report)
           6. SemanticCacheService (store on success)
```

**LangGraph4j graph** (`ResearchPipelineGraphFactory`): `researcher` → `writer` → `reviewer` → optional `reviser` loop (max 2) → `finalize_*` or `human_approval` when review score &lt; threshold.

| Graph node | Agent / logic | Code |
|------------|----------------|------|
| Researcher | Hybrid RAG + synthesis | `ResearcherAgent` → `AdvancedRagService.retrieve()` |
| Writer | Report from brief | `WriterAgent` + `prompts/writer-system.txt` |
| Reviewer | JSON review + score | `ReviewerAgent` + `prompts/reviewer-system.txt` |
| Reviser | Report revision | `WriterAgent.revise()` |
| Human approval | Queue for operator | `HumanApprovalGate` → `ApprovalController` |
| No data | Empty KB path | `finish_no_data` node when RAG returns nothing |

**Orchestration entry:** `OrchestratorService.execute()` — wraps `graph.invoke()`, `CostTracker` trace `research-pipeline`.

**Document + research:** `POST /api/research/with-document` ingests via `DocumentIngestionService` (Tika parse, chunk, embed, **BM25** index) then runs the same pipeline. Default question used if omitted.

**SSE:** `GET /api/research/stream` — input guardrails + graph; **no** output guardrails / semantic cache (same graph as sync).

---

## Feature catalog (what we have & where it lives)

### Research API & application layer

| Feature | Description | Where used |
|---------|-------------|------------|
| JSON research | Question + optional `skipCache` | `ResearchController` → `ResearchExecutionService` → `OrchestratorService` |
| Research with file upload | Multipart `file`, optional `question`, `category`, `skipCache` | `ResearchController.researchWithDocument()`, console **Research** tab |
| Research response DTO | Status, report, review, brief, metadata (incl. upload info) | `research-common` → `ResearchResponse` |
| Pipeline runner (shared) | Guardrails + cache + graph + output check | `research-app` → `application/ResearchExecutionService.java` |

### RAG & knowledge base

| Feature | Description | Where used |
|---------|-------------|------------|
| PGVector store | Embeddings table `app.pgvector.*` | `RagConfig.researchEmbeddingStore`, all ingestion |
| Query planning | Rewrite / decompose queries | `QueryPlanner` ← `AdvancedRagService` |
| Multi-query retrieval | Several query variants | `MultiQueryRetriever` ← `AdvancedRagService` |
| Hybrid retrieval | BM25 + vector + RRF fusion | `HybridRetriever`, `BM25Retriever` ← `AdvancedRagService` |
| Metadata filter | Category / tenant / time / source filters | `MetadataFilter` ← `AdvancedRagService` |
| Re-ranking | LLM scores chunks | `ReRankingService` ← `AdvancedRagService` |
| Contextual compression | Trim chunks to relevant sentences | `ContextualCompressor` ← `AdvancedRagService` |
| Full RAG orchestration | Steps above chained | `AdvancedRagService` — **`ResearcherAgent.research()`**, eval runners (`RegressionTestRunner`, `ABTestService`) |
| Eval / debug retrieval only | No compression | `AdvancedRagService.retrieveWithoutCompression()` — `EvalController`, benchmarks |
| Basic file ingest | Tika → chunk → embed + BM25 | `DocumentIngestionService` — `/api/documents/upload`, `/api/research/with-document` |
| Basic text ingest | Raw text + metadata | `DocumentIngestionService` — `/api/documents/ingest-text` |
| Production data pipeline | Clean, dedupe, version, BM25 | `DataPipelineService` — `/api/data/ingest`, versioning APIs |
| Document versions | ACTIVE / SUPERSEDED rows | `DocumentVersion`, `DocumentVersionRepository` — `/api/data/versions` |
| Reindex | Rebuild search index | `ReindexService` — `POST /api/data/reindex` |
| Index health / stats | Pipeline counters | `DataController` — `/api/data/index-health`, `/api/data/pipeline-stats` |
| Sample KB text | Bundled reference doc | `research-app/src/main/resources/knowledge-base/sample-ai-research.txt` (ingest via API or pipeline) |
| Chunking | Document / text segments | `ChunkingService` — ingestion + data pipeline |

### Safety & guardrails

| Feature | Description | Where used |
|---------|-------------|------------|
| Input guardrail chain | Moderation → injection → PII redact | `GuardrailChain.processInput()` — `ResearchExecutionService`, SSE `ResearchController` |
| OpenAI Moderation | Free moderation API | `OpenAiModerationGuardrail` — inside `GuardrailChain` |
| Prompt injection | Regex + fast-model classifier | `PromptInjectionDetector` — inside `GuardrailChain` |
| PII redaction | Email, phone, SSN, card, IP placeholders | `PiiRedactor` — inside `GuardrailChain` (redact, not block) |
| Output guardrails | Moderation + LLM content check | `GuardrailChain.processOutput()` — `ResearchExecutionService` after report |
| Content moderator | Domain-oriented output LLM check | `ContentModerator` — output chain after OpenAI moderation |
| Retrieved-doc injection scan | Poisoned RAG chunk patterns | `RetrievedDocInjectionScanner` — **implemented, not yet wired** into `ResearcherAgent` / `AdvancedRagService` |
| Security audit log | Query/tool audit persistence | `AuditLogService`, `AuditLog` — `/api/security/audit*` (populate via other flows when integrated) |
| Tool usage guard | Limits / patterns on tool calls | `ToolUsageGuard` — `/api/security/tool-usage-stats` |
| Tenant context | Default tenant for audit | `TenantContext` + `app.security.default-tenant` |
| Admin API key filter | `X-API-Key` when `API_KEY` set | `AdminApiKeyFilter` — `/api/admin`, `/api/dx`, `/api/security` |
| Blocked request errors | HTTP mapping | `GuardrailBlockedException` — `GlobalExceptionHandler` |

### Workflow & human-in-the-loop

| Feature | Description | Where used |
|---------|-------------|------------|
| Durable workflow run | JPA state + audit around pipeline | `ResumableWorkflowService` — `WorkflowController` `/api/workflow/start` |
| Workflow status / audit | DB-backed history | `WorkflowController` `/{id}/status`, `/{id}/audit` |
| Resume | Re-run pipeline from workflow record | `WorkflowController` `POST /{id}/resume` (full pipeline re-invoke; not graph checkpoint resume) |
| Pending approvals | Low review score queue | `HumanApprovalGate` — graph `human_approval` node |
| Approve / reject | Operator decision | `ApprovalController` — `/api/approvals`, console **Approvals** tab |

### Evaluation (Dokimos)

| Feature | Description | Where used |
|---------|-------------|------------|
| Single RAG eval | Faithfulness, relevance, hallucination (1–10) | `EvaluationService` (Dokimos judges) — `POST /api/eval/run` |
| Gold datasets | JSON under `research-eval/.../gold-datasets/` | `GoldDatasetLoader` — regression, A/B, `GET /api/eval/gold-datasets` |
| Regression suite | RAG + fast model per gold row | `RegressionTestRunner` — `POST /api/eval/regression` |
| A/B prompts / models | Compare variants on gold data | `ABTestService` — `/api/eval/ab-test/*` |
| Model benchmark | Quality + latency powerful vs fast | `ModelBenchmarkService` — `POST /api/strategy/benchmark` |
| Console eval UI | Single eval + regression | `console.js` → **Evaluation** tab |

**Note:** Regression/A/B exercise **RAG + one-shot fast model**, not the full LangGraph multi-agent path.

### Observability (Langfuse via OpenTelemetry)

No Langfuse SDK in-app — spans export over **OTLP**; each `ChatModel` call becomes a GenAI generation in Langfuse (`langchain4j-observation`).

| Piece | Where |
|-------|--------|
| LLM traces / tokens | `ObservationChatModelListener`, `AiConfig` |
| Pipeline parent span (optional) | `@Observed` on `ResearchExecutionService.execute()` |
| Export | `management.opentelemetry.tracing.export.otlp` in `application.yaml` |

```bash
export LANGFUSE_ENABLED=true
export LANGFUSE_SECRET_KEY=sk-lf-...
export LANGFUSE_PROJECT_ID=your-project-id
```

US host: set `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT=https://us.cloud.langfuse.com/api/public/otel/v1/traces`. Local metrics: `/actuator/metrics/gen_ai.client.*`. [Langfuse OTel docs](https://langfuse.com/integrations/native/opentelemetry).

Also: `CostTracker` (`/api/admin/costs*`), `SemanticCacheService`, Dokimos eval (logs/API only — not pushed to Langfuse unless you add that later).

### Model strategy & AI configuration

| Feature | Description | Where used |
|---------|-------------|------------|
| Powerful vs fast models | `gpt-4o` / `gpt-4o-mini` beans | `AiConfig` (`powerfulModel`, `fastModel`) — agents, guardrails, eval |
| Complexity routing | Logged model choice for question | `ModelRouter` — `ResearchExecutionService` (metadata); `app.models.*` |
| Task → model map | Research/write/review mapping | `TaskModelRegistry` — `/api/strategy/registry`, `cost-comparison` |
| Resilient wrapper | Primary + fallback chat | `ResilientModelWrapper` bean in `AiConfig` (available for wiring) |
| Embeddings | `text-embedding-3-small` 512-d | `langchain4j.open-ai.embedding-model` — RAG + cache |

### Developer experience (DX)

| Feature | Description | Where used |
|---------|-------------|------------|
| Prompt registry | Classpath `prompts/*.txt` | `PromptRegistry` — `GET /api/dx/prompts` |
| Prompt test harness | Run template with variables | `PromptTestHarness` — `/api/dx/prompts/test`, `quick-test` |
| Debug mode | Capture request pipeline snapshots | `DebugService` — `/api/dx/debug/*` |
| Prompt files in repo | Researcher / writer / reviewer | `research-agents/src/main/resources/prompts/` |

### Auxiliary APIs (beside main graph)

| Feature | Description | Where used |
|---------|-------------|------------|
| Conversational follow-up | Chat memory per session | `@AiService` `ConversationalResearchService` + `ChatMemoryConfig` — `POST /api/conversation` |
| Structured writer/reviewer | Typed JSON outputs (demo) | `StructuredWriterService`, `StructuredReviewerService` — `/api/structured/*` |
| Image generation | DALL·E-style illustrations | `ImageGenerationService` — `/api/images/*` |
| Web search simulator | Fake search results (demo tool) | `WebSearchSimulatorTool` — not on main LangGraph path |
| Document analysis tool | Vision-style helper (demo) | `DocumentAnalysisTool` — not on main LangGraph path |

### Infrastructure & resilience (beans & config)

These types are **registered** under `research-infra` and configured via `app.constraints` in `application.yaml`. Wire them into filters or the orchestrator when you want hard enforcement on every request.

| Feature | Description | Location | Wired to main `/api/research`? |
|---------|-------------|----------|--------------------------------|
| Semantic cache | Yes | `SemanticCacheService` | **Yes** |
| Model router | Logged only | `ModelRouter` | Partial (logging/metadata) |
| Concurrency limiter | Semaphore on LLM calls | `ConcurrencyLimiter` | No (bean only) |
| Backpressure queue | Reject when queue full | `BackpressureHandler` | No |
| Cost ceiling | Per-request budget check | `CostCeilingEnforcer` | No |
| Latency budget tracker | P95 budget helper | `LatencyBudgetTracker` | No |
| Partial failure handler | Graceful degradation patterns | `PartialFailureHandler` | No |
| Degraded mode | Reduced capability responses | `DegradedModeService` | No |
| Safe default provider | Fallback copy when failing | `SafeDefaultProvider` | No |
| Hallucination detector (infra) | Extra post-hoc check | `failure/HallucinationDetector` | No (separate from Dokimos eval) |

---

## REST API index

| Prefix | Controller | Console tab (if any) |
|--------|------------|----------------------|
| `/api/research` | `ResearchController` | Research |
| `/api/documents` | `DocumentController` | Knowledge |
| `/api/data` | `DataController` | Knowledge |
| `/api/workflow` | `WorkflowController` | Workflow |
| `/api/approvals` | `ApprovalController` | Approvals |
| `/api/eval` | `EvalController` | Evaluation |
| `/api/admin` | `AdminController` | Operations |
| `/api/dx` | `DxController` | — |
| `/api/security` | `SecurityController` | Operations (partial) |
| `/api/strategy` | `ModelStrategyController` | — |
| `/api/conversation` | `ConversationController` | — |
| `/api/structured` | `StructuredOutputController` | — |
| `/api/images` | `ImageController` | — |

---

## Configuration highlights

| Area | Keys | File |
|------|------|------|
| Database + pgvector | `spring.datasource.*`, `app.pgvector.*` | `application.yaml`, `application-prod.yaml` |
| OpenAI | `OPENAI_API_KEY`, `langchain4j.open-ai.*` | `application.yaml` |
| Langfuse OTLP | `LANGFUSE_ENABLED`, `LANGFUSE_SECRET_KEY`, `LANGFUSE_PROJECT_ID`, `OTEL_EXPORTER_OTLP_TRACES_ENDPOINT` | `application.yaml` |
| Semantic cache | `app.cache.*` | `application.yaml` + `CacheConfig` |
| Constraints | `app.constraints.*` | `application.yaml` + `RequestConstraintsConfig` |
| Security / admin key | `app.security.api-key` (`API_KEY`) | `application.yaml`, `AdminApiKeyFilter` |
| Profiles | `dev` / `development`, `prod` | `application-dev.yaml`, `application-development.yaml`, `application-prod.yaml` |
| Docker Compose | `DOCKER_COMPOSE_ENABLED` | optional Postgres on dev |

---

## Production checklist

- Set `SPRING_PROFILES_ACTIVE=prod`, strong `DB_*` passwords, and `API_KEY` for admin/DX/security routes.
- Put a gateway or Spring Security in front of public research endpoints as needed.
- See `docs.html` and `application-prod.yaml` for deployment notes.
- Consider wiring **retrieved-document injection scanning** before production file upload at scale.
- Consider **fail-closed** guardrails (today moderation/injection errors often allow the request).

---

## How the multi-agent API works

Local run: `SPRING_PROFILES_ACTIVE=dev` (or `development`). Production: `prod`.

| What you want | Endpoint | Notes |
|---------------|----------|--------|
| Full pipeline (JSON) | `POST /api/research` | Body: `question`, `skipCache` (use `true` to always run the graph). Returns `researchBrief`, `report`, `review`, `metadata`. |
| Agent outputs as events | `GET /api/research/stream?question=...` | SSE: `research` → `report` → `review` → `done` (no semantic cache / output guardrails). |
| Upload + research | `POST /api/research/with-document` | Multipart `file`; optional `question`, `skipCache`. |
| Prompt templates | `GET /api/dx/prompts` | Agents use `classpath:prompts/*-system.txt` at runtime. |
| RAG-only eval | `POST /api/eval/run` | Dokimos — not the full LangGraph path. |

**Trace in code:** `ResearchController` → `ResearchExecutionService` → `OrchestratorService` → `ResearchPipelineGraphFactory` / `ResearchPipelineState` → agent classes. **Trace in logs:** `LangGraph node`, `Advanced RAG Pipeline`, agent INFO lines.

```bash
curl -s -X POST http://localhost:8080/api/research \
  -H "Content-Type: application/json" \
  -d '{"question":"What is retrieval-augmented generation?","skipCache":true}'
```

---

## Related docs

- In-app: [research-app/src/main/resources/static/docs.html](research-app/src/main/resources/static/docs.html)
- Parent repo pointer: [../README.md](../README.md)