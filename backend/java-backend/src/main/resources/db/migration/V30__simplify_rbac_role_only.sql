DELETE FROM resource_access_grants
WHERE target_type <> 'ROLE';

ALTER TABLE resource_access_grants
    DROP CONSTRAINT IF EXISTS chk_resource_access_grants_target_role;

ALTER TABLE resource_access_grants
    ADD CONSTRAINT chk_resource_access_grants_target_role
    CHECK (target_type = 'ROLE');

UPDATE app_roles
SET permissions_json = '{"ENDPOINTS":{"use":true,"view":true,"manage":true,"allVisible":true},"KEYWORDS":{"use":true,"view":true,"manage":true,"allVisible":true},"SMTP":{"use":true,"view":true,"manage":true,"allVisible":true},"AI_CONFIGS":{"use":true,"view":true,"manage":true,"allVisible":true}}',
    updated_at = CURRENT_TIMESTAMP
WHERE is_system = TRUE
  AND LOWER(name) = 'administrator';

UPDATE app_roles
SET permissions_json = '{"ENDPOINTS":{"use":true,"view":false,"manage":false,"allVisible":false},"KEYWORDS":{"use":true,"view":false,"manage":false,"allVisible":false},"SMTP":{"use":true,"view":false,"manage":false,"allVisible":false},"AI_CONFIGS":{"use":true,"view":false,"manage":false,"allVisible":false}}',
    updated_at = CURRENT_TIMESTAMP
WHERE is_system = TRUE
  AND LOWER(name) <> 'administrator'
  AND permissions_json LIKE '%"create":false%'
  AND permissions_json LIKE '%"edit":false%'
  AND permissions_json LIKE '%"delete":false%';
