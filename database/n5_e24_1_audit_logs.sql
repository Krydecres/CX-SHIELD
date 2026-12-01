-- Migration: n5_e24_1_audit_logs
-- Jira: SCRUM-274 – [E24.1] Nhật ký thao tác hệ thống
-- Description:
--   1. Add SELECT-only RLS policy on public.audit_logs for authenticated users:
--      - OWNER: can read all audit_logs in their business (including branch_id IS NULL).
--      - BRANCH_MANAGER: can read only audit_logs where branch_id IS NOT NULL and
--        they have branch_access to that branch.
--      - No INSERT/UPDATE/DELETE policies for authenticated: only Backend service_role
--        can insert audit_logs, preventing client-side log spoofing or tampering.
--   2. Add RLS policies on public.security_privacy_settings for future use:
--      - OWNER and BRANCH_MANAGER can read.
--      - Only OWNER can insert/update/delete.

DROP POLICY IF EXISTS audit_logs_select_authorized ON public.audit_logs;
CREATE POLICY audit_logs_select_authorized
  ON public.audit_logs
  FOR SELECT
  TO authenticated
  USING (
    private.has_business_role(business_id, array['OWNER'])
    OR (
      private.has_business_role(business_id, array['BRANCH_MANAGER'])
      AND branch_id IS NOT NULL
      AND private.has_branch_access(branch_id)
    )
  );

DROP POLICY IF EXISTS security_privacy_settings_select_managers ON public.security_privacy_settings;
CREATE POLICY security_privacy_settings_select_managers
  ON public.security_privacy_settings
  FOR SELECT
  TO authenticated
  USING (
    private.has_business_role(business_id, array['OWNER', 'BRANCH_MANAGER'])
  );

DROP POLICY IF EXISTS security_privacy_settings_manage_owner ON public.security_privacy_settings;
CREATE POLICY security_privacy_settings_manage_owner
  ON public.security_privacy_settings
  FOR ALL
  TO authenticated
  USING (
    private.has_business_role(business_id, array['OWNER'])
  )
  WITH CHECK (
    private.has_business_role(business_id, array['OWNER'])
  );
