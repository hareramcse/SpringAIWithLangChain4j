-- Async research/workflow run status (console polling; survives restart; shared across app instances).

CREATE TABLE IF NOT EXISTS research_async_runs (
    run_id       VARCHAR(32) PRIMARY KEY,
    workflow_id  BIGINT,
    phase        VARCHAR(64)  NOT NULL,
    phase_label  VARCHAR(255) NOT NULL,
    complete     BOOLEAN      NOT NULL DEFAULT FALSE,
    error        TEXT,
    result_json  TEXT,
    started_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_research_async_runs_workflow_active
    ON research_async_runs (workflow_id, complete, updated_at DESC)
    WHERE workflow_id IS NOT NULL;