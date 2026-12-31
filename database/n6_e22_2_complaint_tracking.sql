-- SCRUM-299 / E22.2: customer-visible complaint progress messages.
-- CX-Shield stores complaints in feedbacks/incident_tickets and the staff audit
-- trail in ticket_logs, so this table contains only messages safe to expose.
CREATE TABLE IF NOT EXISTS public.complaint_messages (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  feedback_id uuid NOT NULL REFERENCES public.feedbacks(id) ON DELETE CASCADE,
  ticket_id uuid REFERENCES public.incident_tickets(id) ON DELETE SET NULL,
  message_type text NOT NULL CHECK (message_type IN ('STATUS_UPDATE', 'COMPENSATION')),
  body text NOT NULL,
  delivery_status text NOT NULL DEFAULT 'PENDING'
    CHECK (delivery_status IN ('PENDING', 'SENT', 'SIMULATED', 'FAILED')),
  sent_at timestamptz,
  error_message text,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS complaint_messages_feedback_created_idx
  ON public.complaint_messages (feedback_id, created_at DESC);

ALTER TABLE public.complaint_messages ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.complaint_messages FROM anon, authenticated;
GRANT ALL ON public.complaint_messages TO service_role;
