-- ==============================================================================
-- EPIC 12 · E12.3 (D4-08 / SCRUM-292)
-- QUY TẮC TỰ ĐỘNG PHẢN HỒI ĐÁNH GIÁ 5 SAO KHÔNG LỜI NHẮN (RATING-ONLY)
-- Tạo bảng public.auto_reply_rules liên kết với public.reply_templates và
-- public.auto_reply_logs ghi nhận lịch sử/lịch hẹn gửi phản hồi tự nhiên (15–30 phút).
-- Idempotent: chạy lại nhiều lần không lỗi.
-- ==============================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS public.auto_reply_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses (id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches (id) ON DELETE CASCADE,
    is_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    target_rating INTEGER NOT NULL DEFAULT 5 CHECK (target_rating = 5),
    rating_only BOOLEAN NOT NULL DEFAULT TRUE,
    min_delay_minutes INTEGER NOT NULL DEFAULT 15 CHECK (min_delay_minutes >= 5 AND min_delay_minutes <= 120),
    max_delay_minutes INTEGER NOT NULL DEFAULT 30 CHECK (max_delay_minutes >= 5 AND max_delay_minutes <= 120),
    template_ids UUID[] NOT NULL DEFAULT '{}',
    updated_by_user_id UUID REFERENCES public.users (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_auto_reply_delay_order CHECK (min_delay_minutes <= max_delay_minutes)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_auto_reply_rules_scope
    ON public.auto_reply_rules (
        business_id,
        COALESCE(branch_id, '00000000-0000-0000-0000-000000000000'::UUID)
    );

CREATE TABLE IF NOT EXISTS public.auto_reply_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rule_id UUID NOT NULL REFERENCES public.auto_reply_rules (id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES public.businesses (id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches (id) ON DELETE SET NULL,
    google_review_id UUID NOT NULL,
    template_id UUID,
    chosen_reply TEXT NOT NULL,
    delay_minutes INTEGER NOT NULL,
    scheduled_for TIMESTAMPTZ NOT NULL,
    status TEXT NOT NULL DEFAULT 'SCHEDULED',
    executed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_auto_reply_logs_business_created
    ON public.auto_reply_logs (business_id, created_at DESC);

ALTER TABLE public.auto_reply_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.auto_reply_logs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS auto_reply_rules_select_members ON public.auto_reply_rules;
CREATE POLICY auto_reply_rules_select_members ON public.auto_reply_rules
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.memberships m
            WHERE m.business_id = auto_reply_rules.business_id
              AND m.user_id = (SELECT auth.uid())
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
        )
    );

DROP POLICY IF EXISTS auto_reply_rules_write_managers ON public.auto_reply_rules;
CREATE POLICY auto_reply_rules_write_managers ON public.auto_reply_rules
    FOR ALL TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.memberships m
            JOIN public.roles r ON r.id = m.role_id
            WHERE m.business_id = auto_reply_rules.business_id
              AND m.user_id = (SELECT auth.uid())
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
              AND r.name IN ('OWNER', 'BRANCH_MANAGER')
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.memberships m
            JOIN public.roles r ON r.id = m.role_id
            WHERE m.business_id = auto_reply_rules.business_id
              AND m.user_id = (SELECT auth.uid())
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
              AND r.name IN ('OWNER', 'BRANCH_MANAGER')
        )
    );

GRANT SELECT, INSERT, UPDATE ON public.auto_reply_rules TO authenticated;
GRANT SELECT ON public.auto_reply_logs TO authenticated;

COMMIT;

NOTIFY pgrst, 'reload schema';
