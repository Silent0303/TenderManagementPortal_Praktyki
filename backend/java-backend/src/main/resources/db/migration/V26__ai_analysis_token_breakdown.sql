-- =============================================================================
-- V26__ai_analysis_token_breakdown.sql
-- Rozbicie zużycia tokenów w analizach AI: wejście, wyjście, myślenie, cache, razem.
-- =============================================================================

ALTER TABLE ai_analyses
    ADD COLUMN IF NOT EXISTS input_tokens INTEGER,
    ADD COLUMN IF NOT EXISTS output_tokens INTEGER,
    ADD COLUMN IF NOT EXISTS thinking_tokens INTEGER,
    ADD COLUMN IF NOT EXISTS cached_tokens INTEGER,
    ADD COLUMN IF NOT EXISTS total_tokens INTEGER;
