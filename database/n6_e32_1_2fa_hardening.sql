-- ==============================================================================
-- E32.1 / D6-01 — HARDENING 2FA
-- Người dùng chỉ được ĐỌC cấu hình 2FA của chính mình.
-- Mọi ghi (bật/tắt, mã dự phòng, last_verified_at) phải qua backend service_role.
-- Chạy file này trên Supabase SQL Editor sau n6_e32_account_security.sql.
-- ==============================================================================

ALTER TABLE public.two_factor_settings ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS two_factor_settings_own ON public.two_factor_settings;
DROP POLICY IF EXISTS two_factor_settings_select_own ON public.two_factor_settings;

CREATE POLICY two_factor_settings_select_own
    ON public.two_factor_settings
    FOR SELECT
    TO authenticated
    USING (user_id = (SELECT auth.uid()));

-- Không tạo policy INSERT/UPDATE/DELETE:
-- authenticated không thể tự sửa last_verified_at hay bật/tắt 2FA.
-- Backend dùng service_role (bỏ qua RLS) để ghi sau khi xác thực AAL2 / mã dự phòng.
