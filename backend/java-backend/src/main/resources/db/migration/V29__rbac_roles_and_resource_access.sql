CREATE TABLE IF NOT EXISTS app_roles (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(500),
    is_system BOOLEAN NOT NULL DEFAULT FALSE,
    permissions_json TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS app_role_id BIGINT REFERENCES app_roles(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_users_app_role_id ON users (app_role_id);

CREATE TABLE IF NOT EXISTS resource_access_grants (
    id BIGSERIAL PRIMARY KEY,
    resource_type VARCHAR(40) NOT NULL,
    resource_id BIGINT NOT NULL,
    target_type VARCHAR(20) NOT NULL,
    target_id BIGINT NOT NULL,
    CONSTRAINT uq_resource_access_grant UNIQUE (resource_type, resource_id, target_type, target_id)
);

CREATE INDEX IF NOT EXISTS idx_resource_access_grants_target
    ON resource_access_grants (target_type, target_id, resource_type);

CREATE INDEX IF NOT EXISTS idx_resource_access_grants_resource
    ON resource_access_grants (resource_type, resource_id);

INSERT INTO app_roles (name, description, is_system, permissions_json)
VALUES (
    'Administrator',
    'Pełny dostęp do wszystkich zasobów, konfiguracji oraz zarządzania użytkownikami i rolami.',
    TRUE,
    '{"ENDPOINTS":{"use":true,"view":true,"create":true,"edit":true,"delete":true,"test":true,"allVisible":true},"KEYWORDS":{"use":true,"view":true,"create":true,"edit":true,"delete":true,"allVisible":true},"SMTP":{"use":true,"view":true,"create":true,"edit":true,"delete":true,"allVisible":true},"AI_CONFIGS":{"use":true,"view":true,"create":true,"edit":true,"delete":true,"allVisible":true}}'
)
ON CONFLICT (name) DO NOTHING;

INSERT INTO app_roles (name, description, is_system, permissions_json)
VALUES (
    'Użytkownik',
    'Domyślna rola użytkownika — pozwala używać wyłącznie przypisanych zasobów bez edycji konfiguracji.',
    TRUE,
    '{"ENDPOINTS":{"use":true,"view":false,"create":false,"edit":false,"delete":false,"test":false,"allVisible":false},"KEYWORDS":{"use":true,"view":false,"create":false,"edit":false,"delete":false,"allVisible":false},"SMTP":{"use":true,"view":false,"create":false,"edit":false,"delete":false,"allVisible":false},"AI_CONFIGS":{"use":true,"view":false,"create":false,"edit":false,"delete":false,"allVisible":false}}'
)
ON CONFLICT (name) DO NOTHING;

UPDATE users
SET app_role_id = (SELECT id FROM app_roles WHERE name = 'Administrator' LIMIT 1)
WHERE app_role_id IS NULL
  AND UPPER(role) IN ('ROLE_ADMIN', 'ADMIN');

UPDATE users
SET app_role_id = (SELECT id FROM app_roles WHERE name = 'Użytkownik' LIMIT 1)
WHERE app_role_id IS NULL;
