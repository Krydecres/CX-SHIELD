-- ==============================================================================
-- EPIC 36 · E36.2 (SCRUM-479) — D6-11 BẢNG ĐIỀU KHIỂN DOANH THU & TĂNG TRƯỞNG SaaS
-- Người 6 – Bảo mật, trợ giúp & vận hành nền tảng
--
-- Dùng LẠI subscriptions / payments / plans / businesses của Người 5 (E8.x).
-- Không thêm cột vào bảng của họ. Vì workbook không định nghĩa cột "kênh bán"
-- ở bảng nào cả, N6 tạo riêng bảng gán kênh bán cho từng cơ sở và để console
-- D6-11 cập nhật. Mặc định = DIRECT khi chưa gán.
--
-- Chạy trên Supabase SQL Editor. Idempotent.
-- ==============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 1. Kênh bán của từng cơ sở (do đội vận hành gán, không phải dữ liệu thanh toán)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.platform_sales_channels (
    business_id UUID PRIMARY KEY REFERENCES public.businesses (id) ON DELETE CASCADE,
    channel TEXT NOT NULL DEFAULT 'DIRECT'
        CONSTRAINT ck_platform_sales_channels_channel
        CHECK (channel IN ('DIRECT', 'ONLINE', 'PARTNER')),
    note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMENT ON TABLE public.platform_sales_channels IS
    'E36.2 / D6-11 — kênh bán do đội vận hành gán cho từng cơ sở, dùng để tách chỉ số SaaS.';

ALTER TABLE public.platform_sales_channels ENABLE ROW LEVEL SECURITY;
-- Không tạo policy: chỉ backend service role đọc/ghi.

-- Cơ sở cũ mặc định là DIRECT; INSERT ON CONFLICT nên chạy lại không đổi dữ liệu đã gán.
INSERT INTO public.platform_sales_channels (business_id, channel)
SELECT b.id, 'DIRECT'
FROM public.businesses b
WHERE b.deleted_at IS NULL
ON CONFLICT (business_id) DO NOTHING;

-- -----------------------------------------------------------------------------
-- 2. View chỉ số SaaS theo tháng / gói / kênh bán
-- -----------------------------------------------------------------------------
DROP VIEW IF EXISTS public.saas_metrics_monthly;

CREATE VIEW public.saas_metrics_monthly AS
WITH months AS (
    SELECT date_trunc('month', generated)::date AS month_start
    FROM generate_series(
        date_trunc('month', NOW() - INTERVAL '11 months'),
        date_trunc('month', NOW()),
        INTERVAL '1 month'
    ) AS generated
),
business_state AS (
    SELECT
        b.id AS business_id,
        sc.channel,
        COALESCE(p.name, 'CHUA_CO_GOI') AS plan_name,
        b.created_at,
        b.updated_at,
        b.status,
        s.end_date,
        s.status AS subscription_status,
        ROW_NUMBER() OVER (
            PARTITION BY b.id
            ORDER BY s.created_at DESC NULLS LAST, s.start_date DESC NULLS LAST
        ) AS subscription_rank
    FROM public.businesses b
    LEFT JOIN public.platform_sales_channels sc ON sc.business_id = b.id
    LEFT JOIN public.subscriptions s ON s.business_id = b.id
    LEFT JOIN public.plans p ON p.id = s.plan_id
    WHERE b.deleted_at IS NULL
),
paid_payments AS (
    SELECT
        pay.business_id,
        pay.plan_id,
        pay.amount,
        pay.billing_cycle,
        COALESCE(pay.paid_at, pay.created_at) AS booked_at
    FROM public.payments pay
    WHERE COALESCE(pay.paid_at IS NOT NULL, pay.status::text IN ('PAID', 'SUCCESS', 'COMPLETED'))
),
revenue AS (
    SELECT
        date_trunc('month', pp.booked_at)::date AS month_start,
        pp.business_id,
        COALESCE(p.name, 'CHUA_CO_GOI') AS plan_name,
        COALESCE(sc.channel, 'DIRECT') AS channel,
        SUM(
            pp.amount::numeric / CASE
                WHEN pp.billing_cycle::text = 'YEARLY' THEN 12
                WHEN pp.billing_cycle::text = 'QUARTERLY' THEN 3
                WHEN pp.billing_cycle::text = 'MONTHLY' THEN 1
                ELSE 0
            END
        )::bigint AS mrr
    FROM paid_payments pp
    LEFT JOIN public.plans p ON p.id = pp.plan_id
    LEFT JOIN public.platform_sales_channels sc ON sc.business_id = pp.business_id
    GROUP BY 1, 2, 3, 4
),
facts AS (
    SELECT
        m.month_start,
        bs.plan_name,
        bs.channel,
        COUNT(*) FILTER (WHERE bs.created_at >= m.month_start
                           AND bs.created_at < m.month_start + INTERVAL '1 month')::int AS new_businesses,
        COUNT(*) FILTER (WHERE (
            bs.status::text = 'SUSPENDED'
            AND bs.updated_at >= m.month_start
            AND bs.updated_at < m.month_start + INTERVAL '1 month'
        ) OR (
            bs.subscription_rank = 1
            AND bs.end_date >= m.month_start
            AND bs.end_date < m.month_start + INTERVAL '1 month'
            AND bs.subscription_status::text IN ('CANCELLED', 'EXPIRED', 'CHURNED')
        ))::int AS churned_businesses,
        COUNT(*) FILTER (WHERE bs.created_at < m.month_start + INTERVAL '1 month'
            AND NOT (
                (bs.status::text = 'SUSPENDED' AND bs.updated_at < m.month_start + INTERVAL '1 month')
                OR (bs.subscription_rank = 1 AND bs.end_date < m.month_start + INTERVAL '1 month'
                    AND bs.subscription_status::text IN ('CANCELLED', 'EXPIRED', 'CHURNED'))
            ))::int AS active_businesses
    FROM months m
    CROSS JOIN business_state bs
    WHERE bs.created_at < m.month_start + INTERVAL '1 month'
    GROUP BY 1, 2, 3
)
SELECT
    f.month_start,
    f.plan_name,
    f.channel,
    COALESCE(r.mrr, 0)::bigint AS mrr,
    f.new_businesses,
    f.churned_businesses,
    ROUND(
        CASE WHEN f.new_businesses + f.churned_businesses = 0 THEN 0
             ELSE 100.0 * f.churned_businesses / (f.new_businesses + f.churned_businesses)
        END,
        2
    )::numeric(10, 2) AS churn_rate,
    CASE WHEN f.active_businesses = 0 THEN 0
         ELSE COALESCE(r.mrr, 0)::bigint / f.active_businesses
    END::bigint AS arpu
FROM facts f
LEFT JOIN revenue r
    ON r.month_start = f.month_start AND r.plan_name = f.plan_name AND r.channel = f.channel;

COMMENT ON VIEW public.saas_metrics_monthly IS
    'E36.2 / D6-11 — MRR, cơ sở mới, churn và ARPU theo tháng, tách theo gói và kênh bán.';

COMMIT;

NOTIFY pgrst, 'reload schema';
