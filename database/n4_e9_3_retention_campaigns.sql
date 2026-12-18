-- SCRUM-304 (E9.3 / D4-10): Tự động hóa Kịch bản Chăm sóc Khách hàng Cũ (retention_campaigns)
-- Lưu ý: Chỉ lưu migration trong repository, không tự động apply lên môi trường thật.

CREATE TABLE IF NOT EXISTS public.retention_campaigns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches(id) ON DELETE SET NULL,
    name TEXT NOT NULL,
    trigger_type TEXT NOT NULL CHECK (
        trigger_type IN ('BIRTHDAY', 'INACTIVE_30_DAYS', 'VOUCHER_EXPIRING_3_DAYS')
    ),
    trigger_days INTEGER NOT NULL DEFAULT 0 CHECK (trigger_days >= 0 AND trigger_days <= 365),
    channel TEXT NOT NULL CHECK (channel IN ('ZALO_OA', 'SMS')),
    message_template TEXT NOT NULL,
    reward_id UUID,
    reward_label TEXT,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    last_run_at TIMESTAMPTZ,
    last_sent_count INTEGER NOT NULL DEFAULT 0 CHECK (last_sent_count >= 0),
    total_sent_count INTEGER NOT NULL DEFAULT 0 CHECK (total_sent_count >= 0),
    created_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE public.retention_campaigns
    ADD COLUMN IF NOT EXISTS branch_id UUID,
    ADD COLUMN IF NOT EXISTS trigger_days INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS channel TEXT NOT NULL DEFAULT 'ZALO_OA',
    ADD COLUMN IF NOT EXISTS reward_id UUID,
    ADD COLUMN IF NOT EXISTS reward_label TEXT,
    ADD COLUMN IF NOT EXISTS is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS last_run_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS last_sent_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS total_sent_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS created_by UUID,
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_type WHERE typname = 'trigger_type') THEN
        ALTER TYPE public.trigger_type ADD VALUE IF NOT EXISTS 'INACTIVE_30_DAYS';
        ALTER TYPE public.trigger_type ADD VALUE IF NOT EXISTS 'VOUCHER_EXPIRING_3_DAYS';
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_retention_campaigns_business
    ON public.retention_campaigns (business_id, is_enabled);

CREATE INDEX IF NOT EXISTS idx_retention_campaigns_trigger
    ON public.retention_campaigns (business_id, trigger_type);

ALTER TABLE public.retention_campaigns ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS retention_campaigns_select_member ON public.retention_campaigns;
CREATE POLICY retention_campaigns_select_member ON public.retention_campaigns
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1
            FROM public.memberships m
            WHERE m.business_id = retention_campaigns.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
        )
    );

DROP POLICY IF EXISTS retention_campaigns_manage_owner_manager ON public.retention_campaigns;
CREATE POLICY retention_campaigns_manage_owner_manager ON public.retention_campaigns
    FOR ALL
    USING (
        EXISTS (
            SELECT 1
            FROM public.memberships m
            JOIN public.roles r ON r.id = m.role_id
            WHERE m.business_id = retention_campaigns.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
              AND r.name IN ('OWNER', 'BRANCH_MANAGER')
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.memberships m
            JOIN public.roles r ON r.id = m.role_id
            WHERE m.business_id = retention_campaigns.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
              AND r.name IN ('OWNER', 'BRANCH_MANAGER')
        )
    );
