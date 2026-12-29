-- Travel workflow persistence (meaningful names; LangGraph4j saver reads views lg4jthread / lg4jthreadtag / lg4jcheckpoint).

CREATE TABLE IF NOT EXISTS travel_workflow_graph_threads (
    thread_id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    thread_name      VARCHAR(255) UNIQUE NOT NULL,
    parent_thread_id BIGINT,
    is_interrupted   BOOLEAN DEFAULT FALSE NOT NULL,
    message          TEXT,
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE TABLE IF NOT EXISTS travel_workflow_graph_thread_tags (
    thread_id         BIGINT PRIMARY KEY,
    thread_name       VARCHAR(255),
    released_version  INTEGER,
    parent_thread_id  BIGINT,
    is_released       BOOLEAN DEFAULT FALSE NOT NULL,
    is_error          BOOLEAN DEFAULT FALSE NOT NULL,
    message           TEXT,
    created_at        TIMESTAMP
);

CREATE TABLE IF NOT EXISTS travel_workflow_graph_checkpoints (
    checkpoint_id        UUID PRIMARY KEY,
    parent_checkpoint_id UUID,
    thread_id              BIGINT NOT NULL,
    node_id                VARCHAR(255),
    next_node_id           VARCHAR(255),
    state_data             TEXT NOT NULL,
    state_content_type     VARCHAR(100) NOT NULL,
    saved_at               TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_travel_workflow_checkpoints_thread_id
    ON travel_workflow_graph_checkpoints (thread_id);
CREATE INDEX IF NOT EXISTS idx_travel_workflow_checkpoints_thread_saved
    ON travel_workflow_graph_checkpoints (thread_id, saved_at DESC);
CREATE INDEX IF NOT EXISTS idx_travel_workflow_thread_tags_name_version
    ON travel_workflow_graph_thread_tags (thread_name, released_version DESC);

CREATE TABLE IF NOT EXISTS travel_workflow_approval_requests (
    workflow_id            VARCHAR(36) PRIMARY KEY,
    langgraph_thread_id    VARCHAR(128) NOT NULL,
    approval_stage         VARCHAR(32) NOT NULL,
    approval_status        VARCHAR(16) NOT NULL,
    context_json           TEXT,
    created_at_epoch_ms    BIGINT NOT NULL,
    decided_at_epoch_ms    BIGINT
);

CREATE INDEX IF NOT EXISTS idx_travel_workflow_approval_status
    ON travel_workflow_approval_requests (approval_status);

DROP VIEW IF EXISTS lg4jcheckpoint;
DROP VIEW IF EXISTS lg4jthreadtag;
DROP VIEW IF EXISTS lg4jthread;

CREATE VIEW lg4jthread AS
SELECT * FROM travel_workflow_graph_threads;

CREATE VIEW lg4jthreadtag AS
SELECT * FROM travel_workflow_graph_thread_tags;

CREATE VIEW lg4jcheckpoint AS
SELECT * FROM travel_workflow_graph_checkpoints;

COMMENT ON TABLE travel_workflow_graph_threads IS
    'LangGraph workflow threads (workflow id = thread_name); saver uses view lg4jthread.';
COMMENT ON TABLE travel_workflow_graph_thread_tags IS
    'Released LangGraph thread versions; saver uses view lg4jthreadtag.';
COMMENT ON TABLE travel_workflow_graph_checkpoints IS
    'Serialized TravelWorkflowState snapshots; saver uses view lg4jcheckpoint.';
COMMENT ON TABLE travel_workflow_approval_requests IS
    'Human-in-the-loop approval queue keyed by workflow_id.';