-- Migration: n6_e6_3_fix_redeem_voucher_json
-- Jira: SCRUM-612 – [E6.3][M2-08] redeem_voucher trả JSONB lỗi có cấu trúc thay vì RAISE P0001.
--
-- Trước đây public.redeem_voucher (kèm private.redeem_voucher_internal) RAISE EXCEPTION
-- ERRCODE='P0001' cho các lỗi nghiệp vụ (chi nhánh không tồn tại, mã trống, voucher không
-- tìm thấy/đã dùng/đã hủy/hết hạn) khiến backend/PostgREST trả 502 UPSTREAM_ERROR.
-- Bản sửa này trả jsonb_build_object('ok', false, 'errorCode', <code>, 'message', <tiếng Việt>)
-- với mã chuẩn: INVALID_INPUT, BRANCH_NOT_FOUND, VOUCHER_NOT_FOUND, VOUCHER_ALREADY_USED,
-- VOUCHER_CANCELLED, VOUCHER_EXPIRED; thành công kèm 'ok', true.
-- Đồng bộ nội dung với database/n6_e6_3_voucher_redemptions.sql (bản gốc cài mới).

BEGIN;

CREATE INDEX IF NOT EXISTS idx_voucher_redemptions_voucher_id
  ON public.voucher_redemptions (voucher_id);

CREATE OR REPLACE FUNCTION private.redeem_voucher_internal(
  p_business_id uuid,
  p_branch_id uuid,
  p_voucher_code text,
  p_table_gift boolean,
  p_method public.redeem_method
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, private, pg_temp
AS $$
DECLARE
  v_user_id uuid := auth.uid();
  v_cashier_membership_id uuid;
  v_redemption_id uuid;
  v_redeemed_at timestamptz;
  v_voucher_id uuid;
  v_code text;
  v_status text;
  v_expires_at timestamptz;
  v_reward_name text;
  v_reward_type text;
  v_reward_value bigint;
BEGIN
  IF p_branch_id IS NULL THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'INVALID_INPUT',
      'message', 'Vui lòng chọn chi nhánh để đổi quà.'
    );
  END IF;

  IF p_method IS NULL OR p_method NOT IN (
    'POS'::public.redeem_method,
    'MANUAL_CODE'::public.redeem_method,
    'QR_SCAN'::public.redeem_method
  ) THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'INVALID_INPUT',
      'message', 'Phương thức đổi quà không hợp lệ.'
    );
  END IF;

  IF COALESCE(p_table_gift, false) IS DISTINCT FROM
    (p_method = 'POS'::public.redeem_method) THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'INVALID_INPUT',
      'message', 'Phương thức đổi quà không khớp với thao tác tại quầy.'
    );
  END IF;

  IF v_user_id IS NULL OR NOT private.has_business_role(
    p_business_id, ARRAY['OWNER', 'BRANCH_MANAGER', 'CASHIER']
  ) THEN
    RAISE EXCEPTION 'FORBIDDEN: Bạn không có quyền đổi quà tại cơ sở này.'
      USING ERRCODE = '42501';
  END IF;

  -- SCRUM-612: chi nhánh không tồn tại/không thuộc cơ sở trả JSONB có cấu trúc thay vì RAISE.
  IF NOT EXISTS (
    SELECT 1 FROM public.branches b
    WHERE b.id = p_branch_id AND b.business_id = p_business_id
  ) THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'BRANCH_NOT_FOUND',
      'message', 'Không tìm thấy chi nhánh thuộc cơ sở này.'
    );
  END IF;

  IF NOT private.has_branch_access(
    p_branch_id, ARRAY['OWNER', 'BRANCH_MANAGER', 'CASHIER']
  ) THEN
    RAISE EXCEPTION 'FORBIDDEN: Bạn không có quyền đổi quà tại chi nhánh này.'
      USING ERRCODE = '42501';
  END IF;

  SELECT m.id
    INTO v_cashier_membership_id
    FROM public.memberships m
    JOIN public.roles r ON r.id = m.role_id
   WHERE m.user_id = v_user_id
     AND m.business_id = p_business_id
     AND m.status = 'ACTIVE'
     AND m.deleted_at IS NULL
     AND r.business_id = p_business_id
     AND r.name::text = ANY (ARRAY['OWNER', 'BRANCH_MANAGER', 'CASHIER'])
     AND (
       r.name::text = 'OWNER'
       OR EXISTS (
         SELECT 1
           FROM public.branch_access ba
          WHERE ba.membership_id = m.id
            AND ba.branch_id = p_branch_id
       )
     )
   ORDER BY CASE r.name::text
     WHEN 'CASHIER' THEN 0
     WHEN 'BRANCH_MANAGER' THEN 1
     ELSE 2
   END
   LIMIT 1;

  IF v_cashier_membership_id IS NULL THEN
    RAISE EXCEPTION 'FORBIDDEN: Không tìm thấy quyền nhân viên hợp lệ tại chi nhánh này.'
      USING ERRCODE = '42501';
  END IF;

  IF p_voucher_code IS NULL OR btrim(p_voucher_code) = '' THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'INVALID_INPUT',
      'message', 'Vui lòng nhập hoặc quét mã voucher.'
    );
  END IF;

  SELECT v.id, v.code, v.status::text, v.expires_at, r.name, r.type, r.value
    INTO v_voucher_id, v_code, v_status, v_expires_at, v_reward_name, v_reward_type, v_reward_value
    FROM public.vouchers v
    JOIN public.rewards r ON r.id = v.reward_id
   WHERE r.business_id = p_business_id
     AND upper(v.code) = upper(btrim(p_voucher_code))
   FOR UPDATE OF v;

  IF NOT FOUND THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'VOUCHER_NOT_FOUND',
      'message', 'Không tìm thấy voucher thuộc cơ sở này.'
    );
  END IF;

  IF v_status = 'USED'
     OR EXISTS (
       SELECT 1 FROM public.voucher_redemptions vr WHERE vr.voucher_id = v_voucher_id
     ) THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'VOUCHER_ALREADY_USED',
      'message', 'Voucher này đã được đổi trước đó.'
    );
  END IF;

  IF v_status = 'EXPIRED' OR (v_expires_at IS NOT NULL AND v_expires_at <= now()) THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'VOUCHER_EXPIRED',
      'message', 'Voucher đã hết hạn sử dụng.'
    );
  END IF;

  IF v_status = 'CANCELLED' THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'VOUCHER_CANCELLED',
      'message', 'Voucher đã bị hủy và không thể đổi.'
    );
  END IF;

  IF v_status IS DISTINCT FROM 'ACTIVE' THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'VOUCHER_INVALID',
      'message', 'Voucher hiện không thể đổi.'
    );
  END IF;

  UPDATE public.vouchers
     SET status = 'USED'::public.voucher_status,
         updated_at = now()
   WHERE id = v_voucher_id
     AND status = 'ACTIVE'::public.voucher_status;

  IF NOT FOUND THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'VOUCHER_ALREADY_USED',
      'message', 'Voucher này đã được đổi trước đó.'
    );
  END IF;

  INSERT INTO public.voucher_redemptions (
    voucher_id, branch_id, cashier_membership_id, method
  )
  VALUES (
    v_voucher_id,
    p_branch_id,
    v_cashier_membership_id,
    p_method::public.redeem_method
  )
  RETURNING id, redeemed_at INTO v_redemption_id, v_redeemed_at;

  RETURN jsonb_build_object(
    'ok', true,
    'redemptionId', v_redemption_id,
    'method', p_method,
    'voucherCode', v_code,
    'rewardName', v_reward_name,
    'rewardType', v_reward_type,
    'rewardValue', v_reward_value,
    'redeemedAt', v_redeemed_at
  );
END;
$$;

REVOKE ALL ON FUNCTION private.redeem_voucher_internal(
  uuid, uuid, text, boolean, public.redeem_method
) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION public.redeem_voucher(
  p_business_id uuid,
  p_branch_id uuid,
  p_voucher_code text,
  p_table_gift boolean DEFAULT false
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, private, pg_temp
AS $$
BEGIN
  RETURN private.redeem_voucher_internal(
    p_business_id,
    p_branch_id,
    p_voucher_code,
    p_table_gift,
    CASE
      WHEN COALESCE(p_table_gift, false) THEN 'POS'::public.redeem_method
      ELSE 'MANUAL_CODE'::public.redeem_method
    END
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.redeem_voucher(
  p_business_id uuid,
  p_branch_id uuid,
  p_voucher_code text,
  p_table_gift boolean,
  p_method public.redeem_method
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, private, pg_temp
AS $$
BEGIN
  RETURN private.redeem_voucher_internal(
    p_business_id,
    p_branch_id,
    p_voucher_code,
    p_table_gift,
    p_method
  );
END;
$$;

-- SCRUM-612: overload nhận p_method dạng text (chữ ký public.redeem_voucher trên Supabase
-- mà backend/PostgREST gọi qua named notation ... p_method => ?::text). Giá trị không hợp lệ
-- trả INVALID_INPUT có cấu trúc thay vì RAISE P0001.
CREATE OR REPLACE FUNCTION public.redeem_voucher(
  p_business_id uuid,
  p_branch_id uuid,
  p_voucher_code text,
  p_table_gift boolean DEFAULT false,
  p_method text DEFAULT 'MANUAL_CODE'::text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, private, pg_temp
AS $$
DECLARE
  v_method public.redeem_method;
BEGIN
  BEGIN
    v_method := p_method::public.redeem_method;
  EXCEPTION WHEN OTHERS THEN
    RETURN jsonb_build_object(
      'ok', false, 'errorCode', 'INVALID_INPUT',
      'message', 'Phương thức đổi quà không hợp lệ.'
    );
  END;

  RETURN private.redeem_voucher_internal(
    p_business_id,
    p_branch_id,
    p_voucher_code,
    COALESCE(p_table_gift, false),
    v_method
  );
END;
$$;

REVOKE ALL ON FUNCTION public.redeem_voucher(uuid, uuid, text, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.redeem_voucher(uuid, uuid, text, boolean) TO authenticated;
REVOKE ALL ON FUNCTION public.redeem_voucher(
  uuid, uuid, text, boolean, public.redeem_method
) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.redeem_voucher(
  uuid, uuid, text, boolean, public.redeem_method
) TO authenticated;
REVOKE ALL ON FUNCTION public.redeem_voucher(
  uuid, uuid, text, boolean, text
) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.redeem_voucher(
  uuid, uuid, text, boolean, text
) TO authenticated;

COMMIT;

NOTIFY pgrst, 'reload schema';
