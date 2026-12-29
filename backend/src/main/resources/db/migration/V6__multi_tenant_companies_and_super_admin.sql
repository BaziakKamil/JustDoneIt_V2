CREATE TABLE companies (
    id           UUID         PRIMARY KEY,
    slug         VARCHAR(64)  NOT NULL,
    name         VARCHAR(255) NOT NULL,
    is_active    BOOLEAN      NOT NULL DEFAULT TRUE,
    max_users    INTEGER,
    max_projects INTEGER,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_companies_slug UNIQUE (slug),
    CONSTRAINT chk_companies_slug_format CHECK (slug ~ '^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$'),
    CONSTRAINT chk_companies_max_users CHECK (max_users IS NULL OR max_users >= 1),
    CONSTRAINT chk_companies_max_projects CHECK (max_projects IS NULL OR max_projects >= 1)
);

ALTER TABLE users
    ADD COLUMN company_id UUID;

ALTER TABLE projects
    ADD COLUMN company_id UUID;

ALTER TABLE notifications
    ADD COLUMN company_id UUID;

DO $$
DECLARE
    default_company_id CONSTANT UUID := '00000000-0000-4000-8000-000000000001';
BEGIN
    IF EXISTS (SELECT 1 FROM users)
       OR EXISTS (SELECT 1 FROM projects)
       OR EXISTS (SELECT 1 FROM notifications) THEN
        INSERT INTO companies (id, slug, name, is_active, max_users, max_projects, created_at, updated_at)
        VALUES (default_company_id, 'justdoneit', 'JustDoneIt', TRUE, NULL, NULL, NOW(), NOW())
        ON CONFLICT (slug) DO NOTHING;

        UPDATE users
        SET company_id = default_company_id
        WHERE company_id IS NULL;

        UPDATE projects
        SET company_id = default_company_id
        WHERE company_id IS NULL;

        UPDATE notifications
        SET company_id = default_company_id
        WHERE company_id IS NULL;
    END IF;
END $$;

ALTER TABLE users
    DROP CONSTRAINT chk_users_role,
    DROP CONSTRAINT uq_users_username;

DROP INDEX IF EXISTS uq_users_email;
DROP INDEX IF EXISTS uq_users_phone;

ALTER TABLE users
    ADD CONSTRAINT fk_users_company FOREIGN KEY (company_id) REFERENCES companies (id),
    ADD CONSTRAINT chk_users_role CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'SUPERVISOR', 'WORKER')),
    ADD CONSTRAINT chk_users_company_role CHECK (
        (role = 'SUPER_ADMIN' AND company_id IS NULL)
        OR (role <> 'SUPER_ADMIN' AND company_id IS NOT NULL)
    );

CREATE UNIQUE INDEX uq_users_company_username
    ON users (company_id, username)
    WHERE company_id IS NOT NULL;

CREATE UNIQUE INDEX uq_users_platform_username
    ON users (username)
    WHERE company_id IS NULL;

CREATE UNIQUE INDEX uq_users_company_email
    ON users (company_id, email)
    WHERE company_id IS NOT NULL AND email IS NOT NULL;

CREATE UNIQUE INDEX uq_users_platform_email
    ON users (email)
    WHERE company_id IS NULL AND email IS NOT NULL;

CREATE UNIQUE INDEX uq_users_company_phone
    ON users (company_id, phone)
    WHERE company_id IS NOT NULL AND phone IS NOT NULL;

CREATE UNIQUE INDEX uq_users_platform_phone
    ON users (phone)
    WHERE company_id IS NULL AND phone IS NOT NULL;

CREATE INDEX idx_users_company_id
    ON users (company_id)
    WHERE company_id IS NOT NULL;

ALTER TABLE projects
    ALTER COLUMN company_id SET NOT NULL,
    ADD CONSTRAINT fk_projects_company FOREIGN KEY (company_id) REFERENCES companies (id);

DROP INDEX IF EXISTS idx_projects_status;
DROP INDEX IF EXISTS idx_projects_created_at;

CREATE INDEX idx_projects_company_status ON projects (company_id, status);
CREATE INDEX idx_projects_company_created_at ON projects (company_id, created_at DESC);

ALTER TABLE notifications
    ALTER COLUMN company_id SET NOT NULL,
    ADD CONSTRAINT fk_notifications_company FOREIGN KEY (company_id) REFERENCES companies (id);

DROP INDEX IF EXISTS idx_notifications_recipient_created;
DROP INDEX IF EXISTS idx_notifications_recipient_unread;

CREATE INDEX idx_notifications_company_recipient_created
    ON notifications (company_id, recipient_user_id, created_at DESC);

CREATE INDEX idx_notifications_company_recipient_unread
    ON notifications (company_id, recipient_user_id)
    WHERE is_read = FALSE;
