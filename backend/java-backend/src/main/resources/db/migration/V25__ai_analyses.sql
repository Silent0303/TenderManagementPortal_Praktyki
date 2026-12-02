-- =============================================================================
-- V25__ai_analyses.sql
-- Historia analiz AI per użytkownik dla raportów (fetch_runs).
-- =============================================================================

CREATE TABLE IF NOT EXISTS ai_analyses (
    id BIGSERIAL PRIMARY KEY,
    owner_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    fetch_run_id BIGINT REFERENCES fetch_runs(id) ON DELETE SET NULL,
    ai_config_id BIGINT REFERENCES ai_configs(id) ON DELETE SET NULL,
    model_name VARCHAR(200) NOT NULL,
    mode VARCHAR(40) NOT NULL DEFAULT 'TENDER_ANALYSIS',
    user_prompt TEXT NOT NULL,
    result_markdown TEXT,
    recommendations_json TEXT,
    endpoint_stats_json TEXT,
    endpoint_findings_json TEXT,
    usage_json TEXT,
    auto_observed_ids TEXT,
    analyzed_tenders_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ai_analyses_owner_created
    ON ai_analyses (owner_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_ai_analyses_fetch_run
    ON ai_analyses (fetch_run_id);
