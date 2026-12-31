-- SCRUM-652: fix business lookup through the POS integration branch.
CREATE OR REPLACE FUNCTION public.award_loyalty_points(
  p_business_id uuid, p_customer_id uuid, p_source_type text, p_source_id uuid, p_amount bigint DEFAULT 0
) RETURNS integer LANGUAGE plpgsql SET search_path = pg_catalog, public AS $$
DECLARE
  v_customer uuid;
  v_account uuid;
  v_points integer;
  v_unit bigint;
  v_awarded integer;
  v_inserted integer;
BEGIN
  IF p_source_type NOT IN ('SURVEY_COMPLETED', 'PAYMENT_SUCCESS') OR p_source_id IS NULL THEN RETURN 0; END IF;
  IF p_source_type = 'SURVEY_COMPLETED' THEN
    SELECT s.business_id, s.customer_id INTO p_business_id, v_customer
      FROM public.survey_responses sr JOIN public.survey_sessions s ON s.id = sr.session_id
     WHERE sr.id = p_source_id;
    IF NOT FOUND THEN RETURN 0; END IF;
    IF v_customer IS NULL THEN
      SELECT c.id INTO v_customer FROM public.survey_responses sr
        JOIN public.survey_sessions s ON s.id = sr.session_id
        JOIN public.pos_transactions pt ON pt.id = s.pos_transaction_id
        JOIN public.pos_integrations i ON i.id = pt.integration_id
        JOIN public.branches b ON b.id = i.branch_id
        JOIN public.customers c ON c.business_id = b.business_id AND c.phone = pt.customer_phone
       WHERE sr.id = p_source_id LIMIT 1;
      IF v_customer IS NULL THEN
        INSERT INTO public.customers (id, business_id)
          VALUES (gen_random_uuid(), p_business_id) RETURNING id INTO v_customer;
      END IF;
    END IF;
  ELSE
    SELECT b.business_id, c.id INTO p_business_id, v_customer
      FROM public.pos_transactions pt
      JOIN public.pos_integrations i ON i.id = pt.integration_id
      JOIN public.branches b ON b.id = i.branch_id
      LEFT JOIN public.customers c ON c.business_id = b.business_id AND c.phone = pt.customer_phone
     WHERE pt.id = p_source_id;
    IF NOT FOUND THEN RETURN 0; END IF;
  END IF;
  v_customer := COALESCE(v_customer, p_customer_id);
  IF v_customer IS NULL AND p_source_type = 'PAYMENT_SUCCESS' THEN
    INSERT INTO public.customers (id, business_id, phone)
      SELECT gen_random_uuid(), b.business_id, pt.customer_phone
        FROM public.pos_transactions pt JOIN public.pos_integrations i ON i.id = pt.integration_id
        JOIN public.branches b ON b.id = i.branch_id
       WHERE pt.id = p_source_id RETURNING id INTO v_customer;
  END IF;
  IF v_customer IS NULL THEN RETURN 0; END IF;
  SELECT points_per_time, amount_per_point INTO v_points, v_unit
    FROM public.loyalty_rules
   WHERE business_id = p_business_id AND trigger_type = p_source_type AND enabled
   LIMIT 1;
  IF NOT FOUND THEN RETURN 0; END IF;
  v_awarded := CASE WHEN p_source_type = 'PAYMENT_SUCCESS' AND COALESCE(v_unit, 0) > 0
    THEN floor(greatest(COALESCE(p_amount, 0), 0)::numeric / v_unit)::integer * COALESCE(v_points, 0)
    ELSE COALESCE(v_points, 0) END;
  IF v_awarded <= 0 THEN RETURN 0; END IF;

  INSERT INTO public.loyalty_accounts (customer_id, points) VALUES (v_customer, 0)
    ON CONFLICT (customer_id) DO UPDATE SET customer_id = EXCLUDED.customer_id
    RETURNING id INTO v_account;
  INSERT INTO public.loyalty_transactions
    (account_id, points, reason, pos_transaction_id, business_id, customer_id, source_type, source_id, description)
  VALUES (v_account, v_awarded, p_source_type, CASE WHEN p_source_type = 'PAYMENT_SUCCESS' THEN p_source_id END,
          p_business_id, v_customer, p_source_type, p_source_id, p_source_type)
  ON CONFLICT (business_id, source_type, source_id) WHERE source_id IS NOT NULL DO NOTHING;
  GET DIAGNOSTICS v_inserted = ROW_COUNT;
  IF v_inserted = 0 THEN RETURN 0; END IF;
  UPDATE public.loyalty_accounts SET points = COALESCE(points, 0) + v_awarded, updated_at = now()
   WHERE id = v_account;
  IF p_source_type = 'SURVEY_COMPLETED' THEN
    UPDATE public.survey_sessions SET customer_id = v_customer, updated_at = now()
     WHERE id = (SELECT session_id FROM public.survey_responses WHERE id = p_source_id);
  END IF;
  RETURN v_awarded;
END $$;
REVOKE ALL ON FUNCTION public.award_loyalty_points(uuid, uuid, text, uuid, bigint) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.award_loyalty_points(uuid, uuid, text, uuid, bigint) TO service_role;
