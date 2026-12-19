-- ==============================================================================
-- EPIC 25 · E25.2 (M2-04 / SCRUM-294) — TRANG NHẬN QUÀ CHO NGƯỜI ĐƯỢC GIỚI THIỆU
-- Bảng public.referral_clicks ghi nhận lượt bấm link giới thiệu & lượt chuyển đổi
-- nhận voucher khách mới (dùng chung cho E25.2 và Dashboard thống kê E25.3).
-- Idempotent: chạy lại nhiều lần không lỗi.
-- ==============================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS public.referral_clicks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    referral_id UUID NOT NULL REFERENCES public.referrals (id) ON DELETE CASCADE,
    business_id UUID REFERENCES public.businesses (id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches (id) ON DELETE SET NULL,
    client_ip TEXT,
    user_agent TEXT,
    referee_phone VARCHAR(32),
    referee_name VARCHAR(120),
    voucher_id UUID,
    voucher_code VARCHAR(64),
    clicked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    converted_at TIMESTAMPTZ
);

ALTER TABLE public.referral_clicks
    ADD COLUMN IF NOT EXISTS business_id UUID REFERENCES public.businesses (id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS branch_id UUID REFERENCES public.branches (id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS client_ip TEXT,
    ADD COLUMN IF NOT EXISTS user_agent TEXT,
    ADD COLUMN IF NOT EXISTS referee_phone VARCHAR(32),
    ADD COLUMN IF NOT EXISTS referee_name VARCHAR(120),
    ADD COLUMN IF NOT EXISTS voucher_id UUID,
    ADD COLUMN IF NOT EXISTS voucher_code VARCHAR(64),
    ADD COLUMN IF NOT EXISTS converted_at TIMESTAMPTZ;

CREATE INDEX IF NOT EXISTS idx_referral_clicks_referral_clicked
    ON public.referral_clicks (referral_id, clicked_at DESC);

CREATE INDEX IF NOT EXISTS idx_referral_clicks_business_clicked
    ON public.referral_clicks (business_id, clicked_at DESC)
    WHERE business_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_referral_clicks_referral_phone
    ON public.referral_clicks (referral_id, referee_phone)
    WHERE referee_phone IS NOT NULL;

ALTER TABLE public.referral_clicks ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS referral_clicks_select_business ON public.referral_clicks;
CREATE POLICY referral_clicks_select_business ON public.referral_clicks
    FOR SELECT TO authenticated
    USING (
        business_id IS NOT NULL
        AND EXISTS (
            SELECT 1 FROM public.memberships m
            WHERE m.business_id = referral_clicks.business_id
              AND m.user_id = (SELECT auth.uid())
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
        )
    );

GRANT SELECT ON public.referral_clicks TO authenticated;

COMMIT;

-- SCRUM-636 (E25.2): bổ sung giá trị CONVERTED vào enum public.referral_status để cập nhật trạng thái khi khách nhận quà thành công
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM pg_type t
        JOIN pg_namespace n ON n.oid = t.typnamespace
        WHERE n.nspname = 'public' AND t.typname = 'referral_status'
    ) THEN
        ALTER TYPE public.referral_status ADD VALUE IF NOT EXISTS 'CONVERTED';
    END IF;
END $$;

NOTIFY pgrst, 'reload schema';
