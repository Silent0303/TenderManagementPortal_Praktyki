-- =============================================================================
-- V2__cleanup_legacy.sql
-- Usuwa nieużywaną tabelę cron_config (zastąpioną przez automation_profiles)
-- oraz nieużywaną kolumnę cron_days na istniejących bazach po baseline.
-- =============================================================================

DROP TABLE IF EXISTS cron_config;

ALTER TABLE automation_profiles
    DROP COLUMN IF EXISTS cron_days;
