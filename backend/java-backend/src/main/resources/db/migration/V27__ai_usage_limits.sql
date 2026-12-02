-- =============================================================================
-- V27__ai_usage_limits.sql
-- Twarde limity zużycia AI per użytkownik oraz per konfiguracja klucza AI
-- oraz indeksy pod szybkie agregacje zużycia.
-- =============================================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS ai_daily_analysis_limit INTEGER,
    ADD COLUMN IF NOT EXISTS ai_monthly_token_limit BIGINT;

ALTER TABLE ai_configs
    ADD COLUMN IF NOT EXISTS monthly_token_limit BIGINT;

CREATE INDEX IF NOT EXISTS idx_ai_analyses_owner_created
    ON ai_analyses (owner_user_id, created_at);

CREATE INDEX IF NOT EXISTS idx_ai_analyses_config_created
    ON ai_analyses (ai_config_id, created_at);
