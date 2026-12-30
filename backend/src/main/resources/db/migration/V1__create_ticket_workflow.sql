CREATE TABLE ticket_previews (
    preview_id UUID PRIMARY KEY,
    owner_subject VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (
        status IN ('DRAFT', 'APPROVED', 'REJECTED', 'CREATING', 'UNKNOWN', 'CREATED')
    ),
    current_version BIGINT NOT NULL CHECK (current_version > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ticket_previews_owner_idx
    ON ticket_previews (owner_subject, updated_at DESC);

CREATE TABLE ticket_preview_versions (
    preview_id UUID NOT NULL REFERENCES ticket_previews (preview_id),
    version BIGINT NOT NULL CHECK (version > 0),
    ticket_payload TEXT NOT NULL,
    analysis JSONB NOT NULL,
    payload_sha256 CHAR(64) NOT NULL,
    created_by VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (preview_id, version)
);

CREATE TABLE ticket_approvals (
    approval_id UUID PRIMARY KEY,
    preview_id UUID NOT NULL,
    preview_version BIGINT NOT NULL,
    payload_sha256 CHAR(64) NOT NULL,
    actor_subject VARCHAR(255) NOT NULL,
    decision VARCHAR(10) NOT NULL CHECK (decision IN ('APPROVED', 'REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (preview_id, preview_version)
        REFERENCES ticket_preview_versions (preview_id, version)
);

CREATE INDEX ticket_approvals_current_idx
    ON ticket_approvals (preview_id, preview_version, actor_subject, created_at DESC);

CREATE TABLE ticket_creation_operations (
    operation_id UUID PRIMARY KEY,
    preview_id UUID NOT NULL UNIQUE REFERENCES ticket_previews (preview_id),
    idempotency_key VARCHAR(128) NOT NULL,
    actor_subject VARCHAR(255) NOT NULL,
    preview_version BIGINT NOT NULL,
    payload_sha256 CHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (
        status IN ('CREATING', 'UNKNOWN', 'CREATED', 'FAILED')
    ),
    jira_issue_key VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (actor_subject, idempotency_key),
    FOREIGN KEY (preview_id, preview_version)
        REFERENCES ticket_preview_versions (preview_id, version),
    CHECK ((status = 'CREATED') = (jira_issue_key IS NOT NULL))
);

CREATE TABLE ticket_workflow_audit (
    audit_id UUID PRIMARY KEY,
    preview_id UUID NOT NULL REFERENCES ticket_previews (preview_id),
    actor_subject VARCHAR(255) NOT NULL,
    action VARCHAR(40) NOT NULL,
    preview_version BIGINT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ticket_workflow_audit_preview_idx
    ON ticket_workflow_audit (preview_id, occurred_at);
