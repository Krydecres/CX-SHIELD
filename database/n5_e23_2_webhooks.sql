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

-- Bổ sung cột còn thiếu nếu bảng webhooks đã tồn tại từ schema cũ (SCRUM-556)
ALTER TABLE webhooks
    ADD COLUMN IF NOT EXISTS business_id UUID,
    ADD COLUMN IF NOT EXISTS branch_id UUID,
    ADD COLUMN IF NOT EXISTS name TEXT,
    ADD COLUMN IF NOT EXISTS target_type TEXT,
    ADD COLUMN IF NOT EXISTS endpoint_url TEXT,
    ADD COLUMN IF NOT EXISTS auth_header_name TEXT,
    ADD COLUMN IF NOT EXISTS secret_ciphertext TEXT,
    ADD COLUMN IF NOT EXISTS events TEXT[] NOT NULL DEFAULT '{}',
    ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS created_by UUID,
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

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

-- Bổ sung cột còn thiếu nếu bảng webhook_deliveries đã tồn tại từ schema cũ (SCRUM-556)
ALTER TABLE webhook_deliveries
    ADD COLUMN IF NOT EXISTS webhook_id UUID,
    ADD COLUMN IF NOT EXISTS business_id UUID,
    ADD COLUMN IF NOT EXISTS branch_id UUID,
    ADD COLUMN IF NOT EXISTS event_type TEXT,
    ADD COLUMN IF NOT EXISTS event_id TEXT,
    ADD COLUMN IF NOT EXISTS payload JSONB,
    ADD COLUMN IF NOT EXISTS status TEXT NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS http_status INTEGER,
    ADD COLUMN IF NOT EXISTS attempt_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS error_message TEXT,
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS delivered_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_webhook_deliveries_business_branch_time
    ON webhook_deliveries (business_id, branch_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_webhook_deliveries_webhook_time
    ON webhook_deliveries (webhook_id, created_at DESC);

ALTER TABLE webhooks ENABLE ROW LEVEL SECURITY;
ALTER TABLE webhook_deliveries ENABLE ROW LEVEL SECURITY;

-- Bỏ ràng buộc NOT NULL ở các cột schema cũ (vd: webhooks.url, webhook_deliveries.event) (SCRUM-556)
DO $$
DECLARE
    col RECORD;
BEGIN
    FOR col IN
        SELECT table_name, column_name
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND is_nullable = 'NO'
          AND (
              (table_name = 'webhooks' AND column_name NOT IN (
                  'id', 'business_id', 'branch_id', 'name', 'target_type',
                  'endpoint_url', 'events', 'is_active', 'created_at', 'updated_at'
              ))
              OR
              (table_name = 'webhook_deliveries' AND column_name NOT IN (
                  'id', 'webhook_id', 'business_id', 'branch_id', 'event_type',
                  'event_id', 'payload', 'status', 'attempt_count', 'created_at'
              ))
          )
    LOOP
        EXECUTE format('ALTER TABLE public.%I ALTER COLUMN %I DROP NOT NULL', col.table_name, col.column_name);
    END LOOP;
END $$;
