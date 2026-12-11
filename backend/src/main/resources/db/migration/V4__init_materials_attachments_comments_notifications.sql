CREATE TABLE material_requests (
    id                   UUID PRIMARY KEY,
    project_id           UUID         NOT NULL,
    stage_id             UUID,
    requested_by_id      UUID         NOT NULL,
    target_supervisor_id UUID         NOT NULL,
    item_name            VARCHAR(255) NOT NULL,
    quantity_note        VARCHAR(500),
    status               VARCHAR(32)  NOT NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    resolved_at          TIMESTAMPTZ,
    resolved_by_id       UUID,

    CONSTRAINT fk_material_requests_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_material_requests_stage FOREIGN KEY (stage_id) REFERENCES stages (id) ON DELETE SET NULL,
    CONSTRAINT fk_material_requests_requested_by FOREIGN KEY (requested_by_id) REFERENCES users (id),
    CONSTRAINT fk_material_requests_target_supervisor FOREIGN KEY (target_supervisor_id) REFERENCES users (id),
    CONSTRAINT fk_material_requests_resolved_by FOREIGN KEY (resolved_by_id) REFERENCES users (id),
    CONSTRAINT chk_material_requests_status CHECK (status IN ('OPEN', 'PREPARED', 'RESOLVED')),
    CONSTRAINT chk_material_requests_resolution CHECK (
        (status = 'RESOLVED' AND resolved_at IS NOT NULL AND resolved_by_id IS NOT NULL)
        OR (status <> 'RESOLVED' AND resolved_at IS NULL AND resolved_by_id IS NULL)
    )
);

CREATE INDEX idx_material_requests_project_created ON material_requests (project_id, created_at DESC);
CREATE INDEX idx_material_requests_supervisor_status ON material_requests (target_supervisor_id, status);

CREATE TABLE attachments (
    id              UUID PRIMARY KEY,
    project_id      UUID         NOT NULL,
    stage_id        UUID,
    type            VARCHAR(32)  NOT NULL,
    file_name       VARCHAR(255) NOT NULL,
    mime_type       VARCHAR(128) NOT NULL,
    file_size_bytes BIGINT       NOT NULL,
    storage_key     VARCHAR(512) NOT NULL,
    uploaded_by_id  UUID         NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_attachments_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_attachments_stage FOREIGN KEY (stage_id) REFERENCES stages (id) ON DELETE SET NULL,
    CONSTRAINT fk_attachments_uploaded_by FOREIGN KEY (uploaded_by_id) REFERENCES users (id),
    CONSTRAINT uq_attachments_storage_key UNIQUE (storage_key),
    CONSTRAINT chk_attachments_type CHECK (type IN ('PLAN_PDF', 'SITE_PHOTO', 'STAGE_PHOTO', 'OTHER')),
    CONSTRAINT chk_attachments_file_size CHECK (file_size_bytes > 0 AND file_size_bytes <= 15728640)
);

CREATE INDEX idx_attachments_project_created ON attachments (project_id, created_at DESC);

CREATE TABLE project_comments (
    id         UUID PRIMARY KEY,
    project_id UUID        NOT NULL,
    author_id  UUID        NOT NULL,
    content    TEXT        NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_project_comments_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_project_comments_author FOREIGN KEY (author_id) REFERENCES users (id)
);

CREATE INDEX idx_project_comments_project_created ON project_comments (project_id, created_at DESC);

CREATE TABLE notifications (
    id                UUID PRIMARY KEY,
    recipient_user_id UUID         NOT NULL,
    type              VARCHAR(64)  NOT NULL,
    title             VARCHAR(255) NOT NULL,
    body              TEXT         NOT NULL,
    project_id        UUID,
    is_read           BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at           TIMESTAMPTZ,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_notifications_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE SET NULL,
    CONSTRAINT chk_notifications_type CHECK (
        type IN (
            'MATERIAL_REQUEST_CREATED',
            'MATERIAL_REQUEST_STATUS_CHANGED',
            'STAGE_ASSIGNED',
            'PROJECT_CLOSED',
            'SUPERVISOR_CHANGED'
        )
    ),
    CONSTRAINT chk_notifications_read CHECK (
        (is_read = TRUE AND read_at IS NOT NULL)
        OR (is_read = FALSE AND read_at IS NULL)
    )
);

CREATE INDEX idx_notifications_recipient_created ON notifications (recipient_user_id, created_at DESC);
CREATE INDEX idx_notifications_recipient_unread ON notifications (recipient_user_id) WHERE is_read = FALSE;
