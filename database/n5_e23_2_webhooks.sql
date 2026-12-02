-- SCRUM-283 (E23.2): Webhook gửi sự kiện ra ngoài (D5-13)
-- Lưu ý: Chỉ lưu migration trong repository, không tự động apply lên môi trường thật.

CREATE TABLE IF NOT EXISTS webhooks (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    business_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    name TEXT NOT NULL,
    target_type TEXT NOT NULL CHECK (target_type IN ('SLACK', 'LARK', 'DISCORD', 'CALL_CENTER')),
    endpoint_url TEXT NOT NULL,
    auth_header_name TEXT,
    secret_ciphertext TEXT,
    events TEXT[] NOT NULL DEFAULT '{}',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_webhooks_business_branch
    ON webhooks (business_id, branch_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_webhooks_branch_active
    ON webhooks (branch_id, is_active);

CREATE TABLE IF NOT EXISTS webhook_deliveries (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    webhook_id UUID NOT NULL REFERENCES webhooks(id) ON DELETE CASCADE,
    business_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    event_type TEXT NOT NULL,
    event_id TEXT NOT NULL,
    payload JSONB NOT NULL,
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED')),
    http_status INTEGER,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    delivered_at TIMESTAMPTZ,
    CONSTRAINT uq_webhook_deliveries_webhook_event UNIQUE (webhook_id, event_type, event_id)
);

CREATE INDEX IF NOT EXISTS idx_webhook_deliveries_business_branch_time
    ON webhook_deliveries (business_id, branch_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_webhook_deliveries_webhook_time
    ON webhook_deliveries (webhook_id, created_at DESC);

ALTER TABLE webhooks ENABLE ROW LEVEL SECURITY;
ALTER TABLE webhook_deliveries ENABLE ROW LEVEL SECURITY;
