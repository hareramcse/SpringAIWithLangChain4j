-- Research Assistant — consolidated schema (Flyway)
-- Matches JPA entities, JDBC stores, LangGraph4j PostgresSaverV2, LangChain4j PgVectorEmbeddingStore defaults.

-- ── Extensions ────────────────────────────────────────────────────────────────
CREATE EXTENSION IF NOT EXISTS vector;

-- ── Workflow (JPA) ───────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS workflow_executions (
    id              BIGSERIAL PRIMARY KEY,
    question        TEXT NOT NULL,
    current_state   VARCHAR(64) NOT NULL,
    state_data      TEXT,
    checkpoint_data TEXT,
    revision_count  INTEGER NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ,
    completed_at    TIMESTAMPTZ,
    final_status    VARCHAR(64)
);

CREATE TABLE IF NOT EXISTS workflow_audit_entries (
    id                 BIGSERIAL PRIMARY KEY,
    workflow_id        BIGINT NOT NULL,
    from_state         VARCHAR(64),
    to_state           VARCHAR(64) NOT NULL,
    timestamp          TIMESTAMPTZ NOT NULL,
    agent_name         VARCHAR(128),
    duration_ms        BIGINT,
    estimated_tokens   INTEGER,
    notes              TEXT
);

CREATE INDEX IF NOT EXISTS idx_workflow_audit_workflow_id ON workflow_audit_entries (workflow_id);

-- ── Human-in-the-loop ────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS human_approval_requests (
    pipeline_id      VARCHAR(32) PRIMARY KEY,
    graph_thread_id  VARCHAR(128),
    question         TEXT NOT NULL,
    report           TEXT,
    review_json      TEXT,
    review_score     DOUBLE PRECISION NOT NULL,
    reason           TEXT,
    status           VARCHAR(16) NOT NULL,
    human_feedback   TEXT,
    created_at       BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_human_approval_status ON human_approval_requests (status);

-- ── Document ingest deduplication ────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS document_content_registry (
    content_hash VARCHAR(64) PRIMARY KEY,
    source       VARCHAR(512) NOT NULL,
    category     VARCHAR(64) NOT NULL,
    chunk_count  INTEGER NOT NULL,
    ingested_at  BIGINT NOT NULL
);

-- ── LangGraph checkpoints (V2 renames to research_graph_* + lg4j* compatibility views) ─
CREATE TABLE IF NOT EXISTS LG4JThread (
    thread_id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    thread_name      VARCHAR(255) UNIQUE NOT NULL,
    parent_thread_id BIGINT,
    is_interrupted   BOOLEAN DEFAULT FALSE NOT NULL,
    message          TEXT,
    created_at       TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS LG4JThreadTag (
    thread_id         BIGINT PRIMARY KEY,
    thread_name       VARCHAR(255),
    released_version  INTEGER,
    parent_thread_id  BIGINT,
    is_released       BOOLEAN DEFAULT FALSE NOT NULL,
    is_error          BOOLEAN DEFAULT FALSE NOT NULL,
    message           TEXT,
    created_at        TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS LG4JCheckpoint (
    checkpoint_id        UUID PRIMARY KEY,
    parent_checkpoint_id UUID,
    thread_id            BIGINT NOT NULL,
    node_id              VARCHAR(255),
    next_node_id         VARCHAR(255),
    state_data           TEXT NOT NULL,
    state_content_type   VARCHAR(100) NOT NULL,
    saved_at             TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_lg4jcheckpoint_thread_id ON LG4JCheckpoint (thread_id);
CREATE INDEX IF NOT EXISTS idx_lg4jcheckpoint_thread_id_saved_at_desc
    ON LG4JCheckpoint (thread_id, saved_at DESC);
CREATE INDEX IF NOT EXISTS idx_lg4jthreadtag_thread_name_released_version
    ON LG4JThreadTag (thread_name, released_version DESC);

-- ── Knowledge base embeddings (app.pgvector.table = research_embeddings) ─────
CREATE TABLE IF NOT EXISTS research_embeddings (
    embedding_id UUID PRIMARY KEY,
    embedding    vector(512),
    text         TEXT,
    metadata     JSON
);

-- ── Semantic cache (app.cache.table = semantic_cache) ────────────────────────
CREATE TABLE IF NOT EXISTS semantic_cache (
    embedding_id UUID PRIMARY KEY,
    embedding    vector(512),
    text         TEXT,
    metadata     JSON
);