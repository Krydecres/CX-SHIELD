-- ==============================================================================
-- EPIC 25 · E25.3 (D5-07 / SCRUM-295) — DASHBOARD THỐNG KÊ TỶ LỆ CHUYỂN ĐỔI GIỚI THIỆU
-- Tạo view public.v_referral_conversion_stats tổng hợp lượt bấm, lượt chuyển đổi
-- và xếp hạng khách hàng giới thiệu nhiều khách mới nhất (đại sứ thương hiệu).
-- Idempotent: chạy lại nhiều lần không lỗi.
-- ==============================================================================

BEGIN;

ALTER TABLE public.referrals
    ADD COLUMN IF NOT EXISTS business_id UUID REFERENCES public.businesses (id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS branch_id UUID REFERENCES public.branches (id) ON DELETE SET NULL;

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
    ADD COLUMN IF NOT EXISTS converted_at TIMESTAMPTZ;

CREATE OR REPLACE VIEW public.v_referral_conversion_stats AS
SELECT
    r.id AS referral_id,
    COALESCE(r.business_id, c.business_id) AS business_id,
    r.branch_id,
    r.referrer_customer_id,
    COALESCE(NULLIF(TRIM(c.full_name), ''), c.phone, 'Khách hàng ẩn danh') AS referrer_name,
    c.phone AS referrer_phone,
    r.code AS code,
    COALESCE(r.status::text, 'PENDING') AS status,
    r.created_at,
    COUNT(rc.id) AS total_clicks,
    COUNT(rc.converted_at) AS total_conversions,
    CASE
        WHEN COUNT(rc.id) > 0 THEN ROUND((COUNT(rc.converted_at)::numeric * 100.0) / COUNT(rc.id), 2)
        ELSE 0.00
    END AS conversion_rate_percent,
    MAX(rc.converted_at) AS last_converted_at
FROM public.referrals r
LEFT JOIN public.customers c ON c.id = r.referrer_customer_id
LEFT JOIN public.referral_clicks rc ON rc.referral_id = r.id
GROUP BY
    r.id,
    COALESCE(r.business_id, c.business_id),
    r.branch_id,
    r.referrer_customer_id,
    COALESCE(NULLIF(TRIM(c.full_name), ''), c.phone, 'Khách hàng ẩn danh'),
    c.phone,
    r.code,
    COALESCE(r.status::text, 'PENDING'),
    r.created_at;

GRANT SELECT ON public.v_referral_conversion_stats TO authenticated;

COMMIT;

NOTIFY pgrst, 'reload schema';
