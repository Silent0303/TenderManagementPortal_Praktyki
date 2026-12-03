-- =============================================================================
-- V1__init_schema.sql
-- Pełny docelowy schemat bazy danych (skonsolidowany z dotychczasowych V1–V30).
-- =============================================================================

-- 1. Role aplikacji i system RBAC (wyłącznie na podstawie roli)
CREATE TABLE app_roles (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(500),
    is_system BOOLEAN NOT NULL DEFAULT FALSE,
    permissions_json TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    email VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL,
    app_role_id BIGINT REFERENCES app_roles(id) ON DELETE SET NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    notify_shared_tenders BOOLEAN NOT NULL DEFAULT TRUE,
    notify_shared_reports BOOLEAN NOT NULL DEFAULT TRUE,
    ai_daily_analysis_limit INTEGER,
    ai_monthly_token_limit BIGINT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_app_role_id ON users (app_role_id);

CREATE TABLE resource_access_grants (
    id BIGSERIAL PRIMARY KEY,
    resource_type VARCHAR(40) NOT NULL,
    resource_id BIGINT NOT NULL,
    target_type VARCHAR(20) NOT NULL,
    target_id BIGINT NOT NULL,
    CONSTRAINT uq_resource_access_grant UNIQUE (resource_type, resource_id, target_type, target_id),
    CONSTRAINT chk_resource_access_grants_target_role CHECK (target_type = 'ROLE')
);

CREATE INDEX idx_resource_access_grants_target
    ON resource_access_grants (target_type, target_id, resource_type);
CREATE INDEX idx_resource_access_grants_resource
    ON resource_access_grants (resource_type, resource_id);

-- Domyślne role systemowe
INSERT INTO app_roles (name, description, is_system, permissions_json)
VALUES (
    'Administrator',
    'Pełny dostęp do wszystkich zasobów, konfiguracji oraz zarządzania użytkownikami i rolami.',
    TRUE,
    '{"ENDPOINTS":{"use":true,"view":true,"manage":true,"allVisible":true},"KEYWORDS":{"use":true,"view":true,"manage":true,"allVisible":true},"SMTP":{"use":true,"view":true,"manage":true,"allVisible":true},"AI_CONFIGS":{"use":true,"view":true,"manage":true,"allVisible":true}}'
)
ON CONFLICT (name) DO NOTHING;

INSERT INTO app_roles (name, description, is_system, permissions_json)
VALUES (
    'Użytkownik',
    'Domyślna rola użytkownika — pozwala używać wyłącznie przypisanych zasobów bez edycji konfiguracji.',
    TRUE,
    '{"ENDPOINTS":{"use":true,"view":false,"manage":false,"allVisible":false},"KEYWORDS":{"use":true,"view":false,"manage":false,"allVisible":false},"SMTP":{"use":true,"view":false,"manage":false,"allVisible":false},"AI_CONFIGS":{"use":true,"view":false,"manage":false,"allVisible":false}}'
)
ON CONFLICT (name) DO NOTHING;

-- 2. Grupy i członkostwo użytkowników
CREATE TABLE app_groups (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    parent_id BIGINT REFERENCES app_groups(id) ON DELETE CASCADE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_app_groups_parent_id ON app_groups (parent_id);

CREATE TABLE app_group_members (
    id BIGSERIAL PRIMARY KEY,
    group_id BIGINT NOT NULL REFERENCES app_groups(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_app_group_members_group_user UNIQUE (group_id, user_id)
);

CREATE INDEX idx_app_group_members_group_id ON app_group_members (group_id);
CREATE INDEX idx_app_group_members_user_id ON app_group_members (user_id);

-- 3. Zasoby konfiguracyjne (Endpointy, Słowa kluczowe, SMTP, Integracje AI)
CREATE TABLE api_endpoints (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    url TEXT NOT NULL,
    http_method VARCHAR(10) NOT NULL DEFAULT 'GET',
    payload TEXT,
    link_template TEXT,
    detail_url_template VARCHAR(1000),
    notes TEXT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    last_sync_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE keyword_categories (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    keywords TEXT NOT NULL,
    score INTEGER NOT NULL DEFAULT 10,
    is_excluded BOOLEAN NOT NULL DEFAULT FALSE,
    color VARCHAR(20) NOT NULL DEFAULT '#93c5fd',
    light_text BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE smtp_accounts (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    smtp_host VARCHAR(150) NOT NULL,
    smtp_port INTEGER NOT NULL DEFAULT 587,
    smtp_username VARCHAR(150) NOT NULL,
    smtp_password VARCHAR(255) NOT NULL
);

CREATE TABLE ai_configs (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    provider VARCHAR(40) NOT NULL,
    base_url VARCHAR(500),
    api_key TEXT NOT NULL,
    default_model VARCHAR(200),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    monthly_token_limit BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 4. Katalog przetargów, aktualizacje, przestrzeń robocza użytkownika i przesłane
CREATE TABLE tenders (
    id BIGSERIAL PRIMARY KEY,
    external_id VARCHAR(100) NOT NULL UNIQUE,
    title TEXT NOT NULL,
    description TEXT,
    status VARCHAR(50) NOT NULL DEFAULT 'NEW',
    score INT NOT NULL DEFAULT 0,
    publication_date TIMESTAMP WITH TIME ZONE,
    submission_deadline TIMESTAMP WITH TIME ZONE,
    group_key VARCHAR(255),
    has_unread_update BOOLEAN NOT NULL DEFAULT FALSE,
    last_updated_at TIMESTAMP WITH TIME ZONE,
    last_update_checked_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_tenders_external_id ON tenders (external_id);
CREATE INDEX idx_tenders_status ON tenders (status);
CREATE INDEX idx_tenders_group_key ON tenders (group_key);

CREATE TABLE tender_updates (
    id BIGSERIAL PRIMARY KEY,
    tender_id BIGINT NOT NULL REFERENCES tenders(id) ON DELETE CASCADE,
    version_number INTEGER NOT NULL DEFAULT 1,
    external_id VARCHAR(150),
    title TEXT NOT NULL,
    description TEXT,
    submission_deadline TIMESTAMP WITH TIME ZONE,
    change_summary TEXT,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    detected_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_tender_updates_tender_id ON tender_updates (tender_id);

CREATE TABLE user_tenders (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    tender_id BIGINT NOT NULL REFERENCES tenders(id) ON DELETE CASCADE,
    status VARCHAR(50) NOT NULL DEFAULT 'NEW',
    score INTEGER NOT NULL DEFAULT 0,
    score_breakdown TEXT,
    has_unread_update BOOLEAN NOT NULL DEFAULT FALSE,
    last_read_update_version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_user_tenders_user_tender UNIQUE (user_id, tender_id)
);

CREATE INDEX idx_user_tenders_user_status ON user_tenders (user_id, status);
CREATE INDEX idx_user_tenders_tender_id ON user_tenders (tender_id);
CREATE INDEX idx_user_tenders_user_score ON user_tenders (user_id, score);

CREATE TABLE shared_tenders (
    id BIGSERIAL PRIMARY KEY,
    tender_id BIGINT NOT NULL REFERENCES tenders(id) ON DELETE CASCADE,
    sender_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    recipient_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    note VARCHAR(500),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_shared_tenders_recipient_tender UNIQUE (recipient_user_id, tender_id)
);

CREATE INDEX idx_shared_tenders_recipient ON shared_tenders (recipient_user_id, created_at DESC);
CREATE INDEX idx_shared_tenders_sender ON shared_tenders (sender_user_id);

-- 5. Raporty (FetchRun), profile automatyzacji i powiadomienia
CREATE TABLE fetch_runs (
    id BIGSERIAL PRIMARY KEY,
    source_type VARCHAR(150) NOT NULL,
    sources_summary TEXT,
    total_fetched INTEGER NOT NULL DEFAULT 0,
    saved_count INTEGER NOT NULL DEFAULT 0,
    excluded_count INTEGER NOT NULL DEFAULT 0,
    zero_score_count INTEGER NOT NULL DEFAULT 0,
    owner_user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
    target_user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
    shared_by_username VARCHAR(100),
    shared_note VARCHAR(500),
    is_read BOOLEAN NOT NULL DEFAULT TRUE,
    user_seq_no INTEGER,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_fetch_runs_target_user ON fetch_runs (target_user_id);
CREATE INDEX idx_fetch_runs_owner ON fetch_runs (owner_user_id);
CREATE INDEX idx_fetch_runs_owner_read ON fetch_runs (owner_user_id, is_read);
CREATE INDEX idx_fetch_runs_target_read ON fetch_runs (target_user_id, is_read);
CREATE INDEX idx_fetch_runs_owner_seq ON fetch_runs (owner_user_id, user_seq_no);

CREATE TABLE fetch_run_tenders (
    fetch_run_id BIGINT NOT NULL REFERENCES fetch_runs(id) ON DELETE CASCADE,
    tender_id BIGINT NOT NULL REFERENCES tenders(id) ON DELETE CASCADE,
    PRIMARY KEY (fetch_run_id, tender_id)
);

CREATE TABLE fetch_run_tender_updates (
    fetch_run_id BIGINT NOT NULL REFERENCES fetch_runs(id) ON DELETE CASCADE,
    tender_update_id BIGINT NOT NULL REFERENCES tender_updates(id) ON DELETE CASCADE,
    PRIMARY KEY (fetch_run_id, tender_update_id)
);

CREATE TABLE automation_profiles (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    schedule_type VARCHAR(30) NOT NULL DEFAULT 'DAILY',
    cron_time VARCHAR(500) NOT NULL DEFAULT '08:00',
    interval_minutes INTEGER DEFAULT 60,
    smtp_account_id BIGINT,
    match_mode VARCHAR(10) NOT NULL DEFAULT 'ANY',
    endpoint_ids TEXT,
    category_ids TEXT,
    category_query TEXT,
    use_category_query BOOLEAN NOT NULL DEFAULT FALSE,
    recipient_emails TEXT,
    notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    abort_on_endpoint_error BOOLEAN NOT NULL DEFAULT FALSE,
    owner_user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
    last_run_at TIMESTAMP WITH TIME ZONE,
    last_run_status TEXT
);

CREATE INDEX idx_automation_profiles_owner ON automation_profiles (owner_user_id);

CREATE TABLE automation_notifications (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT,
    profile_name VARCHAR(150) NOT NULL,
    recipient_user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
    notification_type VARCHAR(40) NOT NULL DEFAULT 'AUTOMATION',
    success BOOLEAN NOT NULL DEFAULT TRUE,
    title VARCHAR(255) NOT NULL,
    summary TEXT,
    details TEXT,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_automation_notifications_created_at ON automation_notifications (created_at DESC);
CREATE INDEX idx_automation_notifications_recipient ON automation_notifications (recipient_user_id, created_at DESC);

-- 6. Historia analiz AI i statystyki zużycia tokenów
CREATE TABLE ai_analyses (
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
    input_tokens INTEGER,
    output_tokens INTEGER,
    thinking_tokens INTEGER,
    cached_tokens INTEGER,
    total_tokens INTEGER,
    auto_observed_ids TEXT,
    analyzed_tenders_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ai_analyses_owner_created ON ai_analyses (owner_user_id, created_at DESC);
CREATE INDEX idx_ai_analyses_config_created ON ai_analyses (ai_config_id, created_at);
CREATE INDEX idx_ai_analyses_fetch_run ON ai_analyses (fetch_run_id);
