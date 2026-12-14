-- Migration: n4_e9_1_thank_you_voucher
-- Jira: SCRUM-275 – [E9.1] Thu thập SĐT và gửi tin cảm ơn qua Zalo / SMS (M2-01)
-- Description:
--   1. Add scheduled_at and error_message to public.outbound_messages for delayed thank-you messages.
--   2. Add thank_you_delay_minutes to public.businesses (0 = immediate, >0 = delayed in minutes).
--   3. Add index on public.outbound_messages(status, scheduled_at) for pending scheduled messages.

ALTER TABLE public.outbound_messages
  ADD COLUMN IF NOT EXISTS scheduled_at timestamptz DEFAULT now(),
  ADD COLUMN IF NOT EXISTS error_message text;

ALTER TABLE public.businesses
  ADD COLUMN IF NOT EXISTS thank_you_delay_minutes integer NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_outbound_messages_pending_scheduled
  ON public.outbound_messages (status, scheduled_at)
  WHERE status = 'PENDING';
