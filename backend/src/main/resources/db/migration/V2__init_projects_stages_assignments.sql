CREATE TABLE projects (
    id               UUID PRIMARY KEY,
    title            VARCHAR(255) NOT NULL,
    address          VARCHAR(500) NOT NULL,
    description      TEXT         NOT NULL,
    status           VARCHAR(32)  NOT NULL,
    closure_reason   TEXT,
    start_date       DATE,
    planned_end_date DATE,
    supervisor_id    UUID         NOT NULL,
    created_by_id    UUID         NOT NULL,
    closed_at        TIMESTAMPTZ,
    closed_by_id     UUID,
    version          BIGINT       NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_projects_supervisor FOREIGN KEY (supervisor_id) REFERENCES users (id),
    CONSTRAINT fk_projects_created_by FOREIGN KEY (created_by_id) REFERENCES users (id),
    CONSTRAINT fk_projects_closed_by FOREIGN KEY (closed_by_id) REFERENCES users (id),
    CONSTRAINT chk_projects_status CHECK (status IN ('PLANNED', 'IN_PROGRESS', 'DELAYED', 'COMPLETED', 'CLOSED')),
    CONSTRAINT chk_projects_dates CHECK (start_date IS NULL OR planned_end_date IS NULL OR planned_end_date >= start_date),
    CONSTRAINT chk_projects_closure CHECK (
        (status = 'CLOSED' AND closure_reason IS NOT NULL AND length(btrim(closure_reason)) > 0 AND closed_at IS NOT NULL AND closed_by_id IS NOT NULL)
        OR (status <> 'CLOSED' AND closure_reason IS NULL AND closed_at IS NULL AND closed_by_id IS NULL)
    )
);

CREATE INDEX idx_projects_status ON projects (status);
CREATE INDEX idx_projects_supervisor_id ON projects (supervisor_id);
CREATE INDEX idx_projects_created_at ON projects (created_at DESC);

CREATE TABLE project_status_history (
    id            UUID PRIMARY KEY,
    project_id    UUID        NOT NULL,
    from_status   VARCHAR(32),
    to_status     VARCHAR(32) NOT NULL,
    changed_by_id UUID        NOT NULL,
    reason        TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_project_status_history_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT fk_project_status_history_changed_by FOREIGN KEY (changed_by_id) REFERENCES users (id),
    CONSTRAINT chk_project_status_history_from CHECK (from_status IS NULL OR from_status IN ('PLANNED', 'IN_PROGRESS', 'DELAYED', 'COMPLETED', 'CLOSED')),
    CONSTRAINT chk_project_status_history_to CHECK (to_status IN ('PLANNED', 'IN_PROGRESS', 'DELAYED', 'COMPLETED', 'CLOSED'))
);

CREATE INDEX idx_project_status_history_project_id ON project_status_history (project_id, created_at DESC);

CREATE TABLE stages (
    id                 UUID PRIMARY KEY,
    project_id         UUID         NOT NULL,
    title              VARCHAR(255) NOT NULL,
    description        TEXT,
    status             VARCHAR(32)  NOT NULL,
    started_at         TIMESTAMPTZ,
    completed_at       TIMESTAMPTZ,
    completion_summary TEXT,
    sort_order         INTEGER      NOT NULL DEFAULT 1,
    version            BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT fk_stages_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT chk_stages_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT chk_stages_sort_order CHECK (sort_order >= 1),
    CONSTRAINT uq_stages_project_sort_order UNIQUE (project_id, sort_order)
);

CREATE TABLE stage_tools (
    stage_id   UUID         NOT NULL,
    tool_order INTEGER      NOT NULL,
    tool_name  VARCHAR(200) NOT NULL,

    PRIMARY KEY (stage_id, tool_order),
    CONSTRAINT fk_stage_tools_stage FOREIGN KEY (stage_id) REFERENCES stages (id) ON DELETE CASCADE
);

CREATE TABLE stage_assignments (
    id                UUID PRIMARY KEY,
    stage_id          UUID        NOT NULL,
    user_id           UUID        NOT NULL,
    assigned_by_id    UUID,
    assignment_source VARCHAR(32) NOT NULL,
    started_at        TIMESTAMPTZ,
    finished_at       TIMESTAMPTZ,

    CONSTRAINT fk_stage_assignments_stage FOREIGN KEY (stage_id) REFERENCES stages (id) ON DELETE CASCADE,
    CONSTRAINT fk_stage_assignments_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_stage_assignments_assigned_by FOREIGN KEY (assigned_by_id) REFERENCES users (id),
    CONSTRAINT uq_stage_assignments_stage_user UNIQUE (stage_id, user_id),
    CONSTRAINT chk_stage_assignments_source CHECK (assignment_source IN ('ASSIGNED', 'SELF_CLAIMED'))
);

CREATE INDEX idx_stage_assignments_user_active ON stage_assignments (user_id) WHERE finished_at IS NULL;
CREATE INDEX idx_stage_assignments_stage_active ON stage_assignments (stage_id) WHERE finished_at IS NULL;

-- Partial index for active refresh token lookups (deferred from Sprint 1 review)
CREATE INDEX idx_refresh_tokens_user_active ON refresh_tokens (user_id) WHERE revoked_at IS NULL;
