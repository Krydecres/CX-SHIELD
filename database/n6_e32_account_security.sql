-- ==============================================================================
-- EPIC 32: Bảo mật Tài khoản & Đăng nhập Doanh nghiệp (2FA & OAuth Domain)
-- Màn hình: D6-01, D6-02, D6-03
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

CREATE INDEX IF NOT EXISTS idx_sso_domain_policies_business
    ON public.sso_domain_policies (business_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_sso_domain_policies_domain_status
    ON public.sso_domain_policies (allowed_domain, status);

-- Theo sơ đồ lớp: SsoDomainPolicy.verified_by : uuid (người xác minh domain).
-- Giữ lại status / verified_at / verification_token vì code đang dùng để phân biệt
-- PENDING và VERIFIED; cột mới chỉ bổ sung, không thay thế.
ALTER TABLE public.sso_domain_policies
    ADD COLUMN IF NOT EXISTS verified_by UUID REFERENCES public.users(id) ON DELETE SET NULL;

-- Theo sơ đồ lớp: PushDevice (E32 — thiết bị nhận thông báo đăng nhập lạ).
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

-- Theo sơ đồ lớp: NotificationPreference (E32 — cấu hình giờ yên tĩnh / mức ưu tiên).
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

-- RLS
ALTER TABLE public.two_factor_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sso_domain_policies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.push_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_preferences ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.login_sessions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS two_factor_settings_own ON public.two_factor_settings;
CREATE POLICY two_factor_settings_own
    ON public.two_factor_settings
    FOR ALL
    TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (user_id = (SELECT auth.uid()));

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

-- ==============================================================================
-- Bổ sung D6-01: đổi mật khẩu định kỳ & khôi phục tài khoản qua SMS OTP
-- ==============================================================================

ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMPTZ;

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

ALTER TABLE public.password_recovery_codes ENABLE ROW LEVEL SECURITY;
-- Không tạo policy: chỉ backend dùng service_role được truy cập.
