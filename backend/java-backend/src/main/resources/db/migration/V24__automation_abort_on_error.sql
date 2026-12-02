-- =============================================================================
-- V24__automation_abort_on_error.sql
-- Opcja przerwania pobierania i nietworzenia raportu w przypadku błędu endpointu.
-- =============================================================================

ALTER TABLE automation_profiles
    ADD COLUMN IF NOT EXISTS abort_on_endpoint_error BOOLEAN NOT NULL DEFAULT FALSE;
