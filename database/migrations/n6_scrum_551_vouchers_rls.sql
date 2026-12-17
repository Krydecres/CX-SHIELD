-- Migration: n6_scrum_551_vouchers_rls
-- SCRUM-551: bật Row Level Security cho public.vouchers (trước đây chưa có RLS/policy nào
-- → mọi role truy cập PostgREST đều đọc/ghi được toàn bộ voucher của mọi cơ sở).
--
-- Nguyên tắc:
--  * service_role (backend Spring Boot dùng Db.service()) có BYPASSRLS trên Supabase
--    → không cần policy, backend không bị ảnh hưởng.
--  * authenticated: chỉ thành viên ACTIVE của cơ sở sở hữu voucher mới được thao tác,
--    trong đó quyền ghi giới hạn OWNER / BRANCH_MANAGER / CASHIER (cùng tập quyền với
--    private.redeem_voucher_internal). Voucher thuộc cơ sở qua rewards.business_id
--    (vouchers không có cột business_id trực tiếp).
--  * anon: không có policy nào → bị chặn toàn bộ.
--  * DELETE: không tạo policy → authenticated không xóa được voucher trực tiếp.
--
-- Lưu ý: policy đọc rewards theo RLS của rewards (rewards_owner_all — chỉ OWNER thấy
-- reward). Luồng thu ngân đổi quà đi qua RPC SECURITY DEFINER redeem_voucher nên
-- không phụ thuộc policy này; truy vấn trực tiếp qua PostgREST bởi non-OWNER sẽ
-- không thấy voucher — chủ ý theo nguyên tắc tối thiểu quyền.

BEGIN;

ALTER TABLE public.vouchers ENABLE ROW LEVEL SECURITY;

-- SELECT: thành viên ACTIVE của cơ sở sở hữu voucher
DROP POLICY IF EXISTS vouchers_select_member ON public.vouchers;
CREATE POLICY vouchers_select_member
  ON public.vouchers
  FOR SELECT
  TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.rewards r
      JOIN public.memberships m ON m.business_id = r.business_id
      WHERE r.id = vouchers.reward_id
        AND m.user_id = auth.uid()
        AND m.status = 'ACTIVE'
        AND m.deleted_at IS NULL
    )
  );

-- INSERT: OWNER / BRANCH_MANAGER / CASHIER của cơ sở sở hữu voucher
DROP POLICY IF EXISTS vouchers_insert_cashier ON public.vouchers;
CREATE POLICY vouchers_insert_cashier
  ON public.vouchers
  FOR INSERT
  TO authenticated
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.rewards r
      JOIN public.memberships m ON m.business_id = r.business_id
      JOIN public.roles ro ON ro.id = m.role_id
      WHERE r.id = vouchers.reward_id
        AND m.user_id = auth.uid()
        AND m.status = 'ACTIVE'
        AND m.deleted_at IS NULL
        AND ro.business_id = r.business_id
        AND ro.name::text = ANY (ARRAY['OWNER', 'BRANCH_MANAGER', 'CASHIER'])
    )
  );

-- UPDATE: OWNER / BRANCH_MANAGER / CASHIER; WITH CHECK giữ voucher không bị
-- chuyển sang reward của cơ sở khác
DROP POLICY IF EXISTS vouchers_update_cashier ON public.vouchers;
CREATE POLICY vouchers_update_cashier
  ON public.vouchers
  FOR UPDATE
  TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.rewards r
      JOIN public.memberships m ON m.business_id = r.business_id
      JOIN public.roles ro ON ro.id = m.role_id
      WHERE r.id = vouchers.reward_id
        AND m.user_id = auth.uid()
        AND m.status = 'ACTIVE'
        AND m.deleted_at IS NULL
        AND ro.business_id = r.business_id
        AND ro.name::text = ANY (ARRAY['OWNER', 'BRANCH_MANAGER', 'CASHIER'])
    )
  )
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.rewards r
      JOIN public.memberships m ON m.business_id = r.business_id
      JOIN public.roles ro ON ro.id = m.role_id
      WHERE r.id = vouchers.reward_id
        AND m.user_id = auth.uid()
        AND m.status = 'ACTIVE'
        AND m.deleted_at IS NULL
        AND ro.business_id = r.business_id
        AND ro.name::text = ANY (ARRAY['OWNER', 'BRANCH_MANAGER', 'CASHIER'])
    )
  );

COMMIT;

NOTIFY pgrst, 'reload schema';
