-- ==============================================================================
-- N6 — EPIC 32: BẢO MẬT TÀI KHOẢN & ĐĂNG NHẬP DOANH NGHIỆP
--
-- Jira:
--   D6-01  Xác thực 2 lớp, đổi mật khẩu định kỳ, khôi phục tài khoản
--   D6-02  Đăng nhập doanh nghiệp bằng Google OAuth giới hạn domain
--   D6-03  Phiên đăng nhập, thiết bị & lịch sử truy cập
--
-- Gộp từ: n6_e32_account_security.sql + n6_e32_security_gaps.sql
-- Chạy được nhiều lần (idempotent).
-- ==============================================================================

BEGIN;

-- ==============================================================================
-- 1. D6-01 — XÁC THỰC HAI LỚP (TOTP)
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.two_factor_settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    method TEXT NOT NULL DEFAULT 'TOTP' CHECK (method IN ('TOTP')),
    secret_encrypted TEXT,
    recovery_codes_hash TEXT[] NOT NULL DEFAULT '{}',
    enabled_at TIMESTAMPTZ,
    last_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_two_factor_settings_user UNIQUE (user_id)
);

-- ==============================================================================
-- 2. D6-02 — CHÍNH SÁCH DOMAIN GOOGLE OAUTH
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.sso_domain_policies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    provider TEXT NOT NULL DEFAULT 'GOOGLE' CHECK (provider IN ('GOOGLE')),
    allowed_domain TEXT NOT NULL,
    enforce_sso BOOLEAN NOT NULL DEFAULT FALSE,
    verification_token TEXT,
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'VERIFIED')),
    verified_at TIMESTAMPTZ,
    updated_by UUID REFERENCES public.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_sso_domain_policies_business_domain UNIQUE (business_id, allowed_domain)
);

-- Theo sơ đồ lớp: SsoDomainPolicy.verified_by (người xác minh domain).
ALTER TABLE public.sso_domain_policies
    ADD COLUMN IF NOT EXISTS verified_by UUID REFERENCES public.users(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_sso_domain_policies_business
    ON public.sso_domain_policies (business_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_sso_domain_policies_domain_status
    ON public.sso_domain_policies (allowed_domain, status);

-- ==============================================================================
-- 3. D6-03 — THIẾT BỊ NHẬN THÔNG BÁO ĐĂNG NHẬP LẠ
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.push_devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    platform TEXT NOT NULL,
    push_token TEXT NOT NULL,
    app_version TEXT,
    last_active_at TIMESTAMPTZ,
    CONSTRAINT uq_push_devices_user_platform_token UNIQUE (user_id, platform, push_token)
);

CREATE INDEX IF NOT EXISTS idx_push_devices_user
    ON public.push_devices (user_id, last_active_at DESC);

-- ==============================================================================
-- 4. D6-03 — TUỲ CHỌN NHẬN THÔNG BÁO (GIỜ YÊN TĨNH, MỨC ƯU TIÊN)
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.notification_preferences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    category TEXT NOT NULL,
    push_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    quiet_from TIME,
    quiet_to TIME,
    min_priority INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uq_notification_preferences_user_category UNIQUE (user_id, category)
);

CREATE INDEX IF NOT EXISTS idx_notification_preferences_user
    ON public.notification_preferences (user_id, category);

-- ==============================================================================
-- 5. D6-03 — PHIÊN ĐĂNG NHẬP & THIẾT BỊ
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.login_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    auth_session_id TEXT,
    device_name TEXT NOT NULL,
    user_agent TEXT,
    ip_address TEXT,
    login_method TEXT NOT NULL DEFAULT 'PASSWORD',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    revoked_at TIMESTAMPTZ,
    revoked_by UUID REFERENCES public.users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_login_sessions_user_created
    ON public.login_sessions (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_login_sessions_user_auth_session
    ON public.login_sessions (user_id, auth_session_id);

-- ==============================================================================
-- 6. D6-01 — ĐỔI MẬT KHẨU ĐỊNH KỲ
-- ==============================================================================
ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMPTZ;

-- ==============================================================================
-- 7. D6-01 — KHÔI PHỤC TÀI KHOẢN BẰNG OTP QUA SMS/EMAIL
-- ==============================================================================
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

-- ==============================================================================
-- 8. RLS CHO TOÀN BỘ BẢNG EPIC 32
-- ==============================================================================
ALTER TABLE public.two_factor_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sso_domain_policies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.push_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_preferences ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.login_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.password_recovery_codes ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS two_factor_settings_own ON public.two_factor_settings;
DROP POLICY IF EXISTS two_factor_settings_select_own ON public.two_factor_settings;
CREATE POLICY two_factor_settings_select_own
    ON public.two_factor_settings
    FOR SELECT
    TO authenticated
    USING (user_id = (SELECT auth.uid()));

DROP POLICY IF EXISTS sso_domain_policies_select_member ON public.sso_domain_policies;
CREATE POLICY sso_domain_policies_select_member
    ON public.sso_domain_policies
    FOR SELECT
    TO authenticated
    USING ((SELECT private.has_business_role(business_id, NULL)));

DROP POLICY IF EXISTS sso_domain_policies_manage_owner ON public.sso_domain_policies;
CREATE POLICY sso_domain_policies_manage_owner
    ON public.sso_domain_policies
    FOR ALL
    TO authenticated
    USING ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])))
    WITH CHECK ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])));

DROP POLICY IF EXISTS push_devices_own ON public.push_devices;
CREATE POLICY push_devices_own
    ON public.push_devices
    FOR ALL
    TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (user_id = (SELECT auth.uid()));

DROP POLICY IF EXISTS notification_preferences_own ON public.notification_preferences;
CREATE POLICY notification_preferences_own
    ON public.notification_preferences
    FOR ALL
    TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (user_id = (SELECT auth.uid()));

DROP POLICY IF EXISTS login_sessions_own ON public.login_sessions;
CREATE POLICY login_sessions_own
    ON public.login_sessions
    FOR ALL
    TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (user_id = (SELECT auth.uid()));

-- password_recovery_codes: KHÔNG tạo policy.
-- Chỉ backend dùng service_role được đọc/ghi để tránh lộ mã OTP.

COMMIT;

-- Buộc PostgREST nạp lại schema để API thấy ngay cột/bảng mới.
NOTIFY pgrst, 'reload schema';
