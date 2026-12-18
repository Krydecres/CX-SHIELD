-- SCRUM-303: redeem a points-priced reward atomically for the signed-in customer card.
CREATE OR REPLACE FUNCTION public.redeem_loyalty_reward(
  p_customer_id uuid, p_business_id uuid, p_reward_id uuid, p_code text
) RETURNS jsonb LANGUAGE plpgsql SET search_path = pg_catalog, public AS $$
DECLARE
  v_account public.loyalty_accounts%ROWTYPE;
  v_reward public.rewards%ROWTYPE;
  v_voucher uuid;
  v_balance integer;
BEGIN
  IF NOT EXISTS (SELECT 1 FROM public.customers WHERE id = p_customer_id AND business_id = p_business_id) THEN
    RETURN jsonb_build_object('ok', false, 'message', 'Không tìm thấy thẻ thành viên tại cơ sở này.');
  END IF;
  SELECT * INTO v_reward FROM public.rewards
   WHERE id = p_reward_id AND business_id = p_business_id AND points_cost > 0 FOR UPDATE;
  IF NOT FOUND THEN RETURN jsonb_build_object('ok', false, 'message', 'Quà đổi điểm không còn khả dụng.'); END IF;
  SELECT * INTO v_account FROM public.loyalty_accounts WHERE customer_id = p_customer_id FOR UPDATE;
  IF NOT FOUND OR COALESCE(v_account.points, 0) < v_reward.points_cost THEN
    RETURN jsonb_build_object('ok', false, 'message', 'Bạn chưa đủ điểm để đổi quà.');
  END IF;
  IF v_reward.expires_at IS NOT NULL AND v_reward.expires_at <= now() THEN
    RETURN jsonb_build_object('ok', false, 'message', 'Quà đổi điểm đã hết hạn.');
  END IF;
  IF v_reward.quantity_limit IS NOT NULL AND
     (SELECT count(*) FROM public.vouchers WHERE reward_id = p_reward_id) >= v_reward.quantity_limit THEN
    RETURN jsonb_build_object('ok', false, 'message', 'Quà đổi điểm đã hết số lượng.');
  END IF;
  INSERT INTO public.vouchers(code, reward_id, customer_id, source, status, expires_at)
  VALUES (p_code, p_reward_id, p_customer_id, 'CAMPAIGN', 'ACTIVE', v_reward.expires_at)
  RETURNING id INTO v_voucher;
  UPDATE public.loyalty_accounts SET points = points - v_reward.points_cost, updated_at = now()
   WHERE id = v_account.id RETURNING points INTO v_balance;
  INSERT INTO public.loyalty_transactions(account_id, business_id, customer_id, points, reason, source_type,
    source_id, description)
  VALUES (v_account.id, p_business_id, p_customer_id, -v_reward.points_cost, 'REDEMPTION', 'REWARD_REDEMPTION',
    v_voucher, 'Đổi quà: ' || v_reward.name);
  RETURN jsonb_build_object('ok', true, 'voucher_code', p_code, 'points_spent', v_reward.points_cost, 'balance', v_balance);
END;
$$;
REVOKE ALL ON FUNCTION public.redeem_loyalty_reward(uuid, uuid, uuid, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.redeem_loyalty_reward(uuid, uuid, uuid, text) TO service_role;
