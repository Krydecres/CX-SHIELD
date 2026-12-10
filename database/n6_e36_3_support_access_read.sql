-- Migration: n6_e36_3_support_access_read
-- Jira: SCRUM-583 – [E36.3][D6-12] Phiên hỗ trợ phải cho phép xem dữ liệu cơ sở
-- Description:
--   1. Thêm private.has_support_access(business_id): true khi người đang đăng nhập
--      có phiên support_access_grants còn hiệu lực (chưa kết thúc, chưa hết hạn)
--      cho đúng cơ sở đó. Hàm SECURITY DEFINER để đọc được bảng chỉ mở cho service role.
--   2. Thêm policy SELECT (chỉ đọc) cho các bảng dữ liệu cơ sở. Không cấp quyền ghi:
--      nhân sự vận hành xem được dữ liệu nhưng mọi thao tác thay đổi vẫn bị chặn.
--   3. Không đụng tới policy hiện có; policy mới chỉ mở thêm đường đọc cho người có phiên.
--
--   Chạy file này trong Supabase SQL Editor sau n6_e36_3_flags_support_access.sql.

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

-- Kiểm tra sau khi chạy: mỗi bảng ở trên phải có policy *_support_read với cmd = 'r'.
-- select tablename, policyname, cmd from pg_policies where policyname like '%support_read%';
