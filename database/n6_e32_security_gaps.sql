-- ==============================================================================
-- EPIC 32 — Bổ sung phần còn thiếu so với user story Jira
-- 1. Chính sách đổi mật khẩu định kỳ (D6-01)
-- 2. Khôi phục tài khoản qua SMS OTP (D6-01)
-- Chạy được nhiều lần (idempotent).
-- ==============================================================================

-- 1. Mốc đổi mật khẩu gần nhất. NULL = chưa từng đổi, dùng created_at làm mốc.
ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMPTZ;

-- 2. Mã OTP khôi phục tài khoản. Chỉ backend (service_role) được đọc/ghi,
--    không mở policy cho anon/authenticated để tránh lộ mã.
CREATE TABLE IF NOT EXISTS public.password_recovery_codes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    channel TEXT NOT NULL DEFAULT 'SMS' CHECK (channel IN ('SMS', 'EMAIL')),
    code_hash TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_password_recovery_codes_user_created
    ON public.password_recovery_codes (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_password_recovery_codes_active
    ON public.password_recovery_codes (user_id, expires_at)
    WHERE consumed_at IS NULL;

ALTER TABLE public.password_recovery_codes ENABLE ROW LEVEL SECURITY;

-- Không tạo policy: mọi truy cập phải đi qua backend dùng service_role.
