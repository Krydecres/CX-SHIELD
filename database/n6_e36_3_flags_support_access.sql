-- ==============================================================================
-- File: database/n6_e36_3_flags_support_access.sql
-- EPIC 36 — Bảng điều khiển Vận hành Nền tảng
--   E36.3 / SCRUM-480 · D6-12
--   Truy cập Hỗ trợ có Kiểm soát & Cờ Tính năng theo Gói
--
-- Ba bảng đúng theo sheet "Phân công CSDL" (dòng 91–93):
--   feature_flags           — cờ tính năng và trạng thái mặc định
--   feature_flag_overrides  — ghi đè theo gói (plan_id) hoặc theo cơ sở (business_id)
--   support_access_grants   — phiên hỗ trợ có thời hạn, tự hết hạn, lưu lý do
--
-- Thứ tự áp dụng của một cờ cho một cơ sở:
--   ghi đè theo cơ sở  >  ghi đè theo gói  >  default_on
--
-- RLS: bật nhưng KHÔNG tạo policy — chỉ backend dùng service role được đọc/ghi,
-- vì đây là cấu hình vận hành nội bộ. Mọi thao tác đều đi qua API có kiểm tra
-- PLATFORM_ADMIN và ghi vào nhật ký thao tác D5-14.
--
-- Idempotent: chạy lại nhiều lần không lỗi, không mất dữ liệu.
-- ==============================================================================

BEGIN;

-- ==============================================================================
-- 1. CỜ TÍNH NĂNG
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.feature_flags (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    key TEXT NOT NULL,
    description TEXT,
    default_on BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_feature_flags_key UNIQUE (key)
);

-- ==============================================================================
-- 2. GHI ĐÈ THEO GÓI HOẶC THEO CƠ SỞ
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.feature_flag_overrides (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    flag_id UUID NOT NULL REFERENCES public.feature_flags (id) ON DELETE CASCADE,
    plan_id UUID REFERENCES public.plans (id) ON DELETE CASCADE,
    business_id UUID REFERENCES public.businesses (id) ON DELETE CASCADE,
    enabled BOOLEAN NOT NULL,
    reason TEXT,
    created_by UUID REFERENCES public.users (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- Một dòng ghi đè phải nhắm tới đúng một đối tượng.
    CONSTRAINT ck_feature_flag_overrides_target
        CHECK (num_nonnulls(plan_id, business_id) = 1)
);

-- Mỗi cờ chỉ có một dòng ghi đè cho một cơ sở, và một dòng cho một gói.
-- Dùng chỉ mục bộ phận vì unique constraint thường không chặn được NULL.
CREATE UNIQUE INDEX IF NOT EXISTS uq_feature_flag_overrides_business
    ON public.feature_flag_overrides (flag_id, business_id)
    WHERE business_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_feature_flag_overrides_plan
    ON public.feature_flag_overrides (flag_id, plan_id)
    WHERE plan_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_feature_flag_overrides_business
    ON public.feature_flag_overrides (business_id);

-- ==============================================================================
-- 3. PHIÊN TRUY CẬP HỖ TRỢ CÓ KIỂM SOÁT
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.support_access_grants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id UUID NOT NULL REFERENCES public.users (id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES public.businesses (id) ON DELETE CASCADE,
    ticket_id UUID REFERENCES public.support_tickets (id) ON DELETE SET NULL,
    reason TEXT NOT NULL,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    ended_at TIMESTAMPTZ,
    CONSTRAINT ck_support_access_grants_window CHECK (expires_at > granted_at)
);

CREATE INDEX IF NOT EXISTS idx_support_access_grants_business
    ON public.support_access_grants (business_id, granted_at DESC);

CREATE INDEX IF NOT EXISTS idx_support_access_grants_admin
    ON public.support_access_grants (admin_user_id, granted_at DESC);

-- Truy vấn nóng: phiên còn hiệu lực của một nhân sự vận hành.
CREATE INDEX IF NOT EXISTS idx_support_access_grants_active
    ON public.support_access_grants (admin_user_id, expires_at DESC)
    WHERE ended_at IS NULL;

-- ==============================================================================
-- 4. RLS — CHỈ SERVICE ROLE
-- ==============================================================================
ALTER TABLE public.feature_flags ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.feature_flag_overrides ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_access_grants ENABLE ROW LEVEL SECURITY;

-- Không tạo policy: cấu hình vận hành nội bộ, chỉ backend (service role) đọc/ghi.

-- ==============================================================================
-- 5. DỮ LIỆU KHỞI TẠO
-- ==============================================================================
INSERT INTO public.feature_flags (key, description, default_on) VALUES
    ('mobile_app', 'Ứng dụng di động cho chủ cơ sở và quản lý chi nhánh (E35.1)', TRUE),
    ('google_review_inbox', 'Hộp thư đánh giá Google và trả lời theo mẫu (D4-07)', TRUE),
    ('saas_metrics', 'Bảng doanh thu và chỉ số tăng trưởng SaaS (D6-11)', FALSE),
    ('platform_console', 'Bảng điều khiển vận hành nền tảng (E36)', TRUE)
ON CONFLICT (key) DO NOTHING;

COMMIT;

-- Buộc PostgREST nạp lại schema để API thấy ngay bảng mới.
NOTIFY pgrst, 'reload schema';
