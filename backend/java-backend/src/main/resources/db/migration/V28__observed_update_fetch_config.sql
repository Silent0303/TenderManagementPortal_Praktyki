ALTER TABLE api_endpoints
    ADD COLUMN IF NOT EXISTS detail_url_template VARCHAR(1000);

ALTER TABLE tenders
    ADD COLUMN IF NOT EXISTS last_update_checked_at TIMESTAMP WITH TIME ZONE;
