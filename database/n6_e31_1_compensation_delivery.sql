-- SCRUM-300: configured compensation vouchers, approval requests and delivery audit.
ALTER TABLE public.incident_tickets
  ADD COLUMN IF NOT EXISTS compensation_reward_id uuid REFERENCES public.rewards(id) ON DELETE SET NULL;

-- Older D4-05 versions stored the reward id in compensation_voucher_id.
UPDATE public.incident_tickets t
   SET compensation_reward_id = t.compensation_voucher_id,
       compensation_voucher_id = NULL
 WHERE t.compensation_reward_id IS NULL
   AND t.compensation_voucher_id IS NOT NULL
   AND EXISTS (SELECT 1 FROM public.rewards r WHERE r.id = t.compensation_voucher_id);

CREATE TABLE IF NOT EXISTS public.compensation_settings (
  business_id uuid PRIMARY KEY REFERENCES public.businesses(id) ON DELETE CASCADE,
  enabled boolean NOT NULL DEFAULT true,
  default_reward_id uuid REFERENCES public.rewards(id) ON DELETE SET NULL,
  preferred_channel public.message_channel NOT NULL DEFAULT 'ZALO',
  fallback_to_sms boolean NOT NULL DEFAULT true,
  updated_by uuid,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.compensation_requests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  feedback_id uuid NOT NULL UNIQUE REFERENCES public.feedbacks(id) ON DELETE CASCADE,
  ticket_id uuid REFERENCES public.incident_tickets(id) ON DELETE SET NULL,
  business_id uuid NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
  reward_id uuid NOT NULL REFERENCES public.rewards(id) ON DELETE RESTRICT,
  voucher_id uuid REFERENCES public.vouchers(id) ON DELETE SET NULL,
  customer_id uuid REFERENCES public.customers(id) ON DELETE SET NULL,
  outbound_message_id uuid REFERENCES public.outbound_messages(id) ON DELETE SET NULL,
  requested_by uuid,
  approved_by uuid,
  status text NOT NULL DEFAULT 'PENDING_APPROVAL'
    CHECK (status IN ('PENDING_APPROVAL','QUEUED','SENT','FAILED','BLOCKED_CONSENT','BLOCKED_CONTACT','CANCELLED')),
  channel public.message_channel,
  error_message text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.complaint_activities (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  feedback_id uuid NOT NULL REFERENCES public.feedbacks(id) ON DELETE CASCADE,
  ticket_id uuid REFERENCES public.incident_tickets(id) ON DELETE SET NULL,
  compensation_request_id uuid REFERENCES public.compensation_requests(id) ON DELETE SET NULL,
  actor_user_id uuid,
  activity_type text NOT NULL,
  message text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS compensation_requests_status_created_idx
  ON public.compensation_requests (status, created_at);
CREATE UNIQUE INDEX IF NOT EXISTS vouchers_complaint_compensation_unique
  ON public.vouchers (complaint_id) WHERE source = 'COMPLAINT_COMPENSATION' AND complaint_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS complaint_activities_feedback_created_idx
  ON public.complaint_activities (feedback_id, created_at DESC);

ALTER TABLE public.compensation_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.compensation_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.complaint_activities ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.compensation_settings, public.compensation_requests, public.complaint_activities
  FROM anon, authenticated;
GRANT ALL ON public.compensation_settings, public.compensation_requests, public.complaint_activities
  TO service_role;
GRANT SELECT ON public.compensation_requests TO authenticated;
DROP POLICY IF EXISTS compensation_requests_select_branch_access ON public.compensation_requests;
CREATE POLICY compensation_requests_select_branch_access ON public.compensation_requests
  FOR SELECT TO authenticated USING (EXISTS (
    SELECT 1 FROM public.feedbacks f
    WHERE f.id = compensation_requests.feedback_id
      AND (SELECT private.has_branch_access(f.branch_id, NULL::text[]))
  ));

-- Keep request state and customer facing activity in sync with the existing delivery worker.
CREATE OR REPLACE FUNCTION public.sync_compensation_delivery_status()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
  v_request_id uuid;
  v_feedback_id uuid;
  v_ticket_id uuid;
  v_status text;
BEGIN
  IF NEW.status IS NOT DISTINCT FROM OLD.status THEN RETURN NEW; END IF;
  v_status := CASE WHEN NEW.status IN ('SENT','DELIVERED') THEN 'SENT' ELSE 'FAILED' END;
  UPDATE public.compensation_requests
     SET status = v_status, error_message = NEW.error_message, updated_at = now()
   WHERE outbound_message_id = NEW.id
   RETURNING id, feedback_id, ticket_id INTO v_request_id, v_feedback_id, v_ticket_id;
  IF v_request_id IS NOT NULL THEN
    INSERT INTO public.complaint_activities(feedback_id, ticket_id, compensation_request_id,
      activity_type, message)
    VALUES (v_feedback_id, v_ticket_id, v_request_id, 'COMPENSATION_' || v_status,
      CASE WHEN v_status = 'SENT' THEN 'Voucher đền bù đã được gửi cho khách.'
           ELSE 'Không gửi được voucher đền bù: ' || coalesce(NEW.error_message, 'lỗi nhà cung cấp') END);
  END IF;
  RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.sync_compensation_delivery_status() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.sync_compensation_delivery_status() TO service_role;

DROP TRIGGER IF EXISTS outbound_messages_compensation_status ON public.outbound_messages;
CREATE TRIGGER outbound_messages_compensation_status
AFTER UPDATE OF status ON public.outbound_messages
FOR EACH ROW EXECUTE FUNCTION public.sync_compensation_delivery_status();

CREATE OR REPLACE FUNCTION public.sync_compensation_sms_fallback()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.template <> 'COMPLAINT_COMPENSATION' OR NEW.channel <> 'SMS' THEN RETURN NEW; END IF;
  UPDATE public.compensation_requests r
     SET outbound_message_id = NEW.id, status = 'QUEUED', channel = 'SMS', updated_at = now()
    FROM public.outbound_messages original
   WHERE r.outbound_message_id = original.id
     AND original.customer_id = NEW.customer_id
     AND original.template = NEW.template
     AND original.channel = 'ZALO'
     AND original.content = NEW.content
     AND original.created_at <= NEW.created_at;
  RETURN NEW;
END;
$$;
REVOKE ALL ON FUNCTION public.sync_compensation_sms_fallback() FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.sync_compensation_sms_fallback() TO service_role;
DROP TRIGGER IF EXISTS outbound_messages_compensation_sms_fallback ON public.outbound_messages;
CREATE TRIGGER outbound_messages_compensation_sms_fallback
AFTER INSERT ON public.outbound_messages
FOR EACH ROW EXECUTE FUNCTION public.sync_compensation_sms_fallback();
