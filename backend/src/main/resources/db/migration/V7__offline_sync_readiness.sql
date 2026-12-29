ALTER TABLE stages
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

UPDATE stages s
SET updated_at = COALESCE(s.completed_at, s.started_at, p.updated_at, NOW())
FROM projects p
WHERE p.id = s.project_id;

ALTER TABLE material_requests
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

UPDATE material_requests
SET updated_at = COALESCE(resolved_at, created_at);

ALTER TABLE notifications
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

UPDATE notifications
SET updated_at = COALESCE(read_at, created_at);

ALTER TABLE attachments
    ADD COLUMN content_sha256 VARCHAR(64),
    ADD CONSTRAINT chk_attachments_content_sha256 CHECK (
        content_sha256 IS NULL OR content_sha256 ~ '^[0-9a-f]{64}$'
    );

CREATE INDEX idx_projects_company_updated_at
    ON projects (company_id, updated_at DESC);

CREATE INDEX idx_notifications_company_recipient_updated
    ON notifications (company_id, recipient_user_id, updated_at DESC);
