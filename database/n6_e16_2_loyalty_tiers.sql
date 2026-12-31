-- SCRUM-297 / E16.2: tier thresholds and automatic member tier assignment.
CREATE UNIQUE INDEX IF NOT EXISTS loyalty_tiers_business_min_points_uidx
  ON public.loyalty_tiers (business_id, min_points);
CREATE INDEX IF NOT EXISTS loyalty_tiers_business_active_min_points_idx
  ON public.loyalty_tiers (business_id, min_points DESC) WHERE status = 'ACTIVE';

ALTER TABLE public.loyalty_tiers ENABLE ROW LEVEL SECURITY;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.loyalty_tiers TO authenticated;
GRANT ALL ON public.loyalty_tiers, public.loyalty_accounts TO service_role;
DROP POLICY IF EXISTS loyalty_tiers_owner_all ON public.loyalty_tiers;
CREATE POLICY loyalty_tiers_owner_all ON public.loyalty_tiers FOR ALL TO authenticated
  USING (EXISTS (SELECT 1 FROM public.memberships m JOIN public.roles r ON r.id = m.role_id
    WHERE m.business_id = loyalty_tiers.business_id AND m.user_id = (SELECT auth.uid()) AND r.name = 'OWNER'))
  WITH CHECK (EXISTS (SELECT 1 FROM public.memberships m JOIN public.roles r ON r.id = m.role_id
    WHERE m.business_id = loyalty_tiers.business_id AND m.user_id = (SELECT auth.uid()) AND r.name = 'OWNER'));

CREATE OR REPLACE FUNCTION public.refresh_loyalty_account_tier()
RETURNS trigger LANGUAGE plpgsql SET search_path = pg_catalog, public AS $$
DECLARE v_business_id uuid;
BEGIN
  SELECT business_id INTO v_business_id FROM public.customers WHERE id = NEW.customer_id;
  UPDATE public.loyalty_accounts a
     SET tier_id = (SELECT t.id FROM public.loyalty_tiers t
                    WHERE t.business_id = v_business_id AND t.status = 'ACTIVE'
                      AND t.min_points <= COALESCE(NEW.points, 0)
                    ORDER BY t.min_points DESC LIMIT 1),
         updated_at = now()
   WHERE a.id = NEW.id;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS loyalty_account_tier_after_points ON public.loyalty_accounts;
CREATE TRIGGER loyalty_account_tier_after_points
  AFTER INSERT OR UPDATE OF points ON public.loyalty_accounts
  FOR EACH ROW EXECUTE FUNCTION public.refresh_loyalty_account_tier();

-- Recalculate accounts if operators change tier thresholds or activate a tier.
CREATE OR REPLACE FUNCTION public.refresh_business_loyalty_tiers()
RETURNS trigger LANGUAGE plpgsql SET search_path = pg_catalog, public AS $$
DECLARE v_business_id uuid;
BEGIN
  IF TG_OP = 'DELETE' THEN
    v_business_id := OLD.business_id;
  ELSE
    v_business_id := NEW.business_id;
  END IF;
  UPDATE public.loyalty_accounts a
     SET tier_id = (SELECT t.id FROM public.loyalty_tiers t
                    JOIN public.customers c ON c.business_id = t.business_id
                    WHERE c.id = a.customer_id AND t.business_id = v_business_id
                      AND t.status = 'ACTIVE' AND t.min_points <= COALESCE(a.points, 0)
                    ORDER BY t.min_points DESC LIMIT 1),
         updated_at = now()
   WHERE EXISTS (SELECT 1 FROM public.customers c WHERE c.id = a.customer_id AND c.business_id = v_business_id);
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS loyalty_tier_recalculate_after_change ON public.loyalty_tiers;
CREATE TRIGGER loyalty_tier_recalculate_after_change
  AFTER INSERT OR UPDATE OR DELETE ON public.loyalty_tiers
  FOR EACH ROW EXECUTE FUNCTION public.refresh_business_loyalty_tiers();
