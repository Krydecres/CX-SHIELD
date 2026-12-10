-- Migration: n6_e36_3_platform_audit
-- Jira: SCRUM-588 – [E36.1][E36.3] Mọi thay đổi cờ tính năng phải có nhật ký
-- Description:
--   Ghi đè theo gói, tạo cờ và đổi giá trị mặc định không thuộc một cơ sở nào, nên
--   audit_logs.business_id phải cho phép NULL để vẫn ghi được nhật ký.
--   RLS hiện có (private.has_business_role(business_id, ...)) trả false với NULL,
--   nên khách hàng không đọc được các dòng cấp nền tảng; chỉ service role thấy.
--
--   Chạy trong Supabase SQL Editor.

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

-- Kiểm tra: is_nullable phải là 'YES'
-- select is_nullable from information_schema.columns
-- where table_schema = 'public' and table_name = 'audit_logs' and column_name = 'business_id';
