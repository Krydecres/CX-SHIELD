DO $$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM public.rewards
    GROUP BY business_id
    HAVING COUNT(*) > 1
  ) THEN
    RAISE EXCEPTION 'Resolve duplicate rewards per business before applying the one-reward configuration.';
  END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_rewards_business_id
  ON public.rewards (business_id);

CREATE OR REPLACE FUNCTION public.issue_survey_reward(
  p_session_id uuid,
  p_customer_id uuid,
  p_voucher_id uuid,
  p_voucher_code text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, pg_temp
AS $$
DECLARE
  v_business_id uuid;
  v_customer_id uuid;
  v_reward_id uuid;
  v_existing_expires_at timestamptz;
  v_existing_status text;
  v_reward_name text;
  v_reward_type text;
  v_reward_value bigint;
  v_quantity_limit integer;
  v_expires_at timestamptz;
  v_conditions text;
  v_existing_code text;
  v_issued_count bigint;
BEGIN
  SELECT s.business_id,
         COALESCE(s.customer_id, p_customer_id),
         r.id,
         r.name,
         r.type,
         r.value,
         r.quantity_limit,
         r.expires_at,
         r.conditions
    INTO v_business_id,
         v_customer_id,
         v_reward_id,
         v_reward_name,
         v_reward_type,
         v_reward_value,
         v_quantity_limit,
         v_expires_at,
         v_conditions
    FROM public.survey_sessions s
    JOIN public.rewards r ON r.business_id = s.business_id
   WHERE s.id = p_session_id
     AND s.status = 'COMPLETED'
   FOR UPDATE OF s, r;

  IF NOT FOUND THEN
    RETURN jsonb_build_object('issued', false);
  END IF;

  SELECT code, expires_at, status::text
    INTO v_existing_code, v_existing_expires_at, v_existing_status
    FROM public.vouchers
   WHERE id = p_voucher_id;

  IF FOUND THEN
    IF v_existing_status IN ('USED', 'EXPIRED') THEN
      RETURN jsonb_build_object('issued', false);
    END IF;
    RETURN jsonb_build_object(
      'issued', true,
      'rewardId', v_reward_id,
      'name', v_reward_name,
      'type', v_reward_type,
      'value', v_reward_value,
      'conditions', v_conditions,
      'expiresAt', v_existing_expires_at,
      'voucherCode', v_existing_code
    );
  END IF;

  IF v_expires_at IS NOT NULL AND v_expires_at <= now() THEN
    RETURN jsonb_build_object('issued', false);
  END IF;

  IF v_quantity_limit IS NOT NULL THEN
    SELECT COUNT(*)
      INTO v_issued_count
      FROM public.vouchers
     WHERE reward_id = v_reward_id;

    IF v_issued_count >= v_quantity_limit THEN
      RETURN jsonb_build_object('issued', false);
    END IF;
  END IF;

  INSERT INTO public.customers (id, business_id)
  VALUES (v_customer_id, v_business_id)
  ON CONFLICT (id) DO NOTHING;

  UPDATE public.survey_sessions
     SET customer_id = v_customer_id,
         updated_at = now()
   WHERE id = p_session_id;

  INSERT INTO public.vouchers (id, code, reward_id, customer_id, source, status, expires_at)
  VALUES (
    p_voucher_id,
    p_voucher_code,
    v_reward_id,
    v_customer_id,
    'REVIEW_REWARD'::public.voucher_source,
    'ACTIVE'::public.voucher_status,
    v_expires_at
  );

  RETURN jsonb_build_object(
    'issued', true,
    'rewardId', v_reward_id,
    'name', v_reward_name,
    'type', v_reward_type,
    'value', v_reward_value,
    'conditions', v_conditions,
    'expiresAt', v_expires_at,
    'voucherCode', p_voucher_code
  );
END;
$$;

REVOKE ALL ON FUNCTION public.issue_survey_reward(uuid, uuid, uuid, text) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.issue_survey_reward(uuid, uuid, uuid, text) TO service_role;

ALTER TABLE public.rewards ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS rewards_owner_all ON public.rewards;
CREATE POLICY rewards_owner_all
  ON public.rewards
  FOR ALL
  TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.memberships m
      JOIN public.roles r ON r.id = m.role_id
      WHERE m.business_id = rewards.business_id
        AND m.user_id = auth.uid()
        AND r.name = 'OWNER'
    )
  )
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.memberships m
      JOIN public.roles r ON r.id = m.role_id
      WHERE m.business_id = rewards.business_id
        AND m.user_id = auth.uid()
        AND r.name = 'OWNER'
    )
  );
