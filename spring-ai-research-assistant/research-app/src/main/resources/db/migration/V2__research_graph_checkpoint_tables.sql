-- Physical tables use domain names; LG4J* views satisfy langgraph4j-postgres-saver SQL (identifiers fold to lowercase).
-- Safe when V1 already created lg4jthread / lg4jthreadtag / lg4jcheckpoint.

DO $$
BEGIN
    IF to_regclass('public.lg4jthread') IS NOT NULL
        AND to_regclass('public.research_graph_threads') IS NULL THEN
        ALTER TABLE lg4jthread RENAME TO research_graph_threads;
    END IF;

    IF to_regclass('public.lg4jthreadtag') IS NOT NULL
        AND to_regclass('public.research_graph_thread_tags') IS NULL THEN
        ALTER TABLE lg4jthreadtag RENAME TO research_graph_thread_tags;
    END IF;

    IF to_regclass('public.lg4jcheckpoint') IS NOT NULL
        AND to_regclass('public.research_graph_checkpoints') IS NULL THEN
        ALTER TABLE lg4jcheckpoint RENAME TO research_graph_checkpoints;
    END IF;
END $$;

-- Fresh installs that skip V1 LG4J names: ensure physical tables exist.
CREATE TABLE IF NOT EXISTS research_graph_threads (
    thread_id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    thread_name      VARCHAR(255) UNIQUE NOT NULL,
    parent_thread_id BIGINT,
    is_interrupted   BOOLEAN DEFAULT FALSE NOT NULL,
    message          TEXT,
    created_at       TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS research_graph_thread_tags (
    thread_id         BIGINT PRIMARY KEY,
    thread_name       VARCHAR(255),
    released_version  INTEGER,
    parent_thread_id  BIGINT,
    is_released       BOOLEAN DEFAULT FALSE NOT NULL,
    is_error          BOOLEAN DEFAULT FALSE NOT NULL,
    message           TEXT,
    created_at        TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS research_graph_checkpoints (
    checkpoint_id        UUID PRIMARY KEY,
    parent_checkpoint_id UUID,
    thread_id            BIGINT NOT NULL,
    node_id              VARCHAR(255),
    next_node_id         VARCHAR(255),
    state_data           TEXT NOT NULL,
    state_content_type   VARCHAR(100) NOT NULL,
    saved_at             TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);

DO $$
BEGIN
    IF to_regclass('public.idx_lg4jcheckpoint_thread_id') IS NOT NULL
        AND to_regclass('public.idx_research_graph_checkpoints_thread_id') IS NULL THEN
        ALTER INDEX idx_lg4jcheckpoint_thread_id
            RENAME TO idx_research_graph_checkpoints_thread_id;
    END IF;
    IF to_regclass('public.idx_lg4jcheckpoint_thread_id_saved_at_desc') IS NOT NULL
        AND to_regclass('public.idx_research_graph_checkpoints_thread_saved') IS NULL THEN
        ALTER INDEX idx_lg4jcheckpoint_thread_id_saved_at_desc
            RENAME TO idx_research_graph_checkpoints_thread_saved;
    END IF;
    IF to_regclass('public.idx_lg4jthreadtag_thread_name_released_version') IS NOT NULL
        AND to_regclass('public.idx_research_graph_thread_tags_name_version') IS NULL THEN
        ALTER INDEX idx_lg4jthreadtag_thread_name_released_version
            RENAME TO idx_research_graph_thread_tags_name_version;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_research_graph_checkpoints_thread_id
    ON research_graph_checkpoints (thread_id);
CREATE INDEX IF NOT EXISTS idx_research_graph_checkpoints_thread_saved
    ON research_graph_checkpoints (thread_id, saved_at DESC);
CREATE INDEX IF NOT EXISTS idx_research_graph_thread_tags_name_version
    ON research_graph_thread_tags (thread_name, released_version DESC);

DROP VIEW IF EXISTS lg4jcheckpoint;
DROP VIEW IF EXISTS lg4jthreadtag;
DROP VIEW IF EXISTS lg4jthread;

CREATE VIEW lg4jthread AS
SELECT * FROM research_graph_threads;

CREATE VIEW lg4jthreadtag AS
SELECT * FROM research_graph_thread_tags;

CREATE VIEW lg4jcheckpoint AS
SELECT * FROM research_graph_checkpoints;

COMMENT ON TABLE research_graph_threads IS
    'LangGraph durable run threads (physical storage; saver uses view lg4jthread).';
COMMENT ON TABLE research_graph_thread_tags IS
    'Released / tagged LangGraph thread versions (physical storage; saver uses view lg4jthreadtag).';
COMMENT ON TABLE research_graph_checkpoints IS
    'LangGraph pipeline state snapshots (physical storage; saver uses view lg4jcheckpoint).';
COMMENT ON TABLE research_embeddings IS
    'Knowledge-base document chunks and embeddings (LangChain4j pgvector schema).';
COMMENT ON TABLE semantic_cache IS
    'Semantic cache entries for similar questions (LangChain4j pgvector schema).';