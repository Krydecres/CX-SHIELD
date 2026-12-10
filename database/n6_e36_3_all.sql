-- ==============================================================================
-- File: database/n6_e36_3_all.sql
-- EPIC 36 — Bảng điều khiển Vận hành Nền tảng
--   E36.3 / D6-12 · SCRUM-480, SCRUM-583, SCRUM-588
--
-- File này GỘP ba migration trước đây của E36.3, chạy một lần là đủ:
--   1. n6_e36_3_flags_support_access.sql  — bảng cờ tính năng + phiên hỗ trợ
--   2. n6_e36_3_support_access_read.sql   — hàm + policy chỉ-đọc cho phiên hỗ trợ
--   3. n6_e36_3_platform_audit.sql        — audit_logs.business_id cho phép NULL
--
-- Thứ tự áp dụng của một cờ cho một cơ sở:
--   ghi đè theo cơ sở  >  ghi đè theo gói  >  default_on
--
-- Idempotent: chạy lại nhiều lần không lỗi, không mất dữ liệu.
-- Chạy trong Supabase SQL Editor. Sau khi chạy, kiểm tra bằng các câu select ở cuối.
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

-- Không tạo policy cho 3 bảng trên: cấu hình vận hành nội bộ, chỉ backend
-- (service role) đọc/ghi. Mọi thao tác đi qua API có kiểm tra PLATFORM_ADMIN
-- và ghi vào nhật ký thao tác D5-14.

-- ==============================================================================
-- 5. DỮ LIỆU KHỞI TẠO
-- ==============================================================================
INSERT INTO public.feature_flags (key, description, default_on) VALUES
    ('mobile_app', 'Ứng dụng di động cho chủ cơ sở và quản lý chi nhánh (E35.1)', TRUE),
    ('google_review_inbox', 'Hộp thư đánh giá Google và trả lời theo mẫu (D4-07)', TRUE),
    ('saas_metrics', 'Bảng doanh thu và chỉ số tăng trưởng SaaS (D6-11)', FALSE),
    ('platform_console', 'Bảng điều khiển vận hành nền tảng (E36)', TRUE)
ON CONFLICT (key) DO NOTHING;

-- ==============================================================================
-- 6. QUYỀN ĐỌC CHO PHIÊN HỖ TRỢ (SCRUM-583)
--    Nhân sự vận hành có phiên còn hiệu lực được ĐỌC dữ liệu cơ sở; không cấp
--    quyền ghi — mọi thao tác thay đổi vẫn bị chặn.
-- ==============================================================================
CREATE SCHEMA IF NOT EXISTS private;

CREATE OR REPLACE FUNCTION private.has_support_access(p_business_id uuid)
RETURNS boolean
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path TO ''
AS $function$
begin
  if p_business_id is null or to_regclass('public.support_access_grants') is null then
    return false;
  end if;

  return exists (
    select 1
    from public.support_access_grants g
    where g.admin_user_id = (select auth.uid())
      and g.business_id = p_business_id
      and g.ended_at is null
      and g.expires_at > now()
  );
end;
$function$;

REVOKE ALL ON FUNCTION private.has_support_access(uuid) FROM public, anon;
GRANT EXECUTE ON FUNCTION private.has_support_access(uuid) TO authenticated, service_role;

-- Bảng có cột business_id: cấp quyền đọc theo đúng cơ sở của phiên hỗ trợ.
DO $$
DECLARE
  t text;
  tables text[] := ARRAY[
    'branches', 'memberships', 'survey_sessions', 'qr_codes', 'feedbacks', 'brand_settings',
    'invoices', 'audit_logs', 'support_tickets', 'notifications', 'alert_rules', 'alert_channels',
    'referrals', 'push_notifications', 'login_sessions'
  ];
BEGIN
  FOREACH t IN ARRAY tables
  LOOP
    IF to_regclass('public.' || t) IS NULL THEN
      CONTINUE;
    END IF;
    BEGIN
      EXECUTE format('DROP POLICY IF EXISTS %I ON public.%I', t || '_support_read', t);
      EXECUTE format(
        'CREATE POLICY %I ON public.%I FOR SELECT TO authenticated USING (private.has_support_access(business_id))',
        t || '_support_read', t);
    EXCEPTION WHEN others THEN
      RAISE NOTICE 'Bỏ qua bảng %: %', t, SQLERRM;
    END;
  END LOOP;
END;
$$;

-- businesses: khóa chính là id.
DO $$
BEGIN
  IF to_regclass('public.businesses') IS NOT NULL THEN
    DROP POLICY IF EXISTS businesses_support_read ON public.businesses;
    CREATE POLICY businesses_support_read
      ON public.businesses
      FOR SELECT
      TO authenticated
      USING (private.has_support_access(id));
  END IF;
END;
$$;

-- survey_responses: chỉ có session_id, suy ra cơ sở qua survey_sessions.
DO $$
BEGIN
  IF to_regclass('public.survey_responses') IS NOT NULL AND to_regclass('public.survey_sessions') IS NOT NULL THEN
    DROP POLICY IF EXISTS survey_responses_support_read ON public.survey_responses;
    CREATE POLICY survey_responses_support_read
      ON public.survey_responses
      FOR SELECT
      TO authenticated
      USING (EXISTS (
        SELECT 1
        FROM public.survey_sessions s
        WHERE s.id = survey_responses.session_id
          AND private.has_support_access(s.business_id)
      ));
  END IF;
END;
$$;

-- ==============================================================================
-- 7. NHẬT KÝ CẤP NỀN TẢNG (SCRUM-588)
--    Ghi đè theo gói, tạo cờ và đổi giá trị mặc định không thuộc một cơ sở nào,
--    nên audit_logs.business_id phải cho phép NULL để vẫn ghi được nhật ký.
--    RLS hiện có (private.has_business_role(business_id, ...)) trả false với NULL,
--    nên khách hàng không đọc được các dòng cấp nền tảng; chỉ service role thấy.
-- ==============================================================================
DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = 'public'
      AND table_name = 'audit_logs'
      AND column_name = 'business_id'
      AND is_nullable = 'NO'
  ) THEN
    ALTER TABLE public.audit_logs ALTER COLUMN business_id DROP NOT NULL;
  END IF;
END;
$$;

COMMIT;

-- Buộc PostgREST nạp lại schema để API thấy ngay bảng mới.
NOTIFY pgrst, 'reload schema';

-- ==============================================================================
-- KIỂM TRA SAU KHI CHẠY
-- ==============================================================================
-- 1) Đủ 3 bảng và 4 cờ khởi tạo:
--    select key, default_on from public.feature_flags order by key;
--
-- 2) Policy chỉ-đọc cho phiên hỗ trợ (mỗi bảng phải có *_support_read, cmd = 'r'):
--    select tablename, policyname, cmd from pg_policies where policyname like '%support_read%';
--
-- 3) audit_logs.business_id phải cho phép NULL (is_nullable = 'YES'):
--    select is_nullable from information_schema.columns
--    where table_schema = 'public' and table_name = 'audit_logs' and column_name = 'business_id';
--
-- 4) Hàm đã tồn tại:
--    select proname from pg_proc p join pg_namespace n on n.oid = p.pronamespace
--    where n.nspname = 'private' and proname = 'has_support_access';
