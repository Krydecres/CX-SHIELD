-- ==============================================================================
-- SCRUM-471 / Jira E33.3: Gửi Yêu cầu Hỗ trợ & Theo dõi Ticket
-- Màn hình D6-06 — cam kết thời gian phản hồi (SLA)
-- Bảng: support_tickets, support_ticket_messages
-- ==============================================================================

CREATE TABLE IF NOT EXISTS public.support_tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    created_by UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    ticket_type TEXT NOT NULL CHECK (ticket_type IN ('TECHNICAL', 'BILLING', 'ACCOUNT', 'FEATURE', 'OTHER')),
    severity TEXT NOT NULL DEFAULT 'NORMAL' CHECK (severity IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    attachment_urls TEXT[] NOT NULL DEFAULT '{}',
    status TEXT NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'CLOSED')),
    assigned_to UUID REFERENCES public.users(id) ON DELETE SET NULL,
    sla_due_at TIMESTAMPTZ NOT NULL,
    first_response_at TIMESTAMPTZ,
    resolved_at TIMESTAMPTZ,
    closed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_support_tickets_business_status
    ON public.support_tickets (business_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_support_tickets_sla
    ON public.support_tickets (status, sla_due_at);

-- Đổi tên bảng tin nhắn cũ nếu tồn tại (giữ nguyên dữ liệu).
ALTER TABLE IF EXISTS public.ticket_messages RENAME TO support_ticket_messages;

CREATE TABLE IF NOT EXISTS public.support_ticket_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES public.support_tickets(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    sender_type TEXT NOT NULL CHECK (sender_type IN ('CUSTOMER', 'STAFF', 'SYSTEM')),
    content TEXT NOT NULL,
    attachment_url TEXT,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_support_ticket_messages_ticket
    ON public.support_ticket_messages (ticket_id, sent_at);

ALTER TABLE public.support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_ticket_messages ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS support_tickets_select_member ON public.support_tickets;
CREATE POLICY support_tickets_select_member
    ON public.support_tickets FOR SELECT TO authenticated
    USING ((SELECT private.has_business_role(business_id, NULL)));

DROP POLICY IF EXISTS support_tickets_insert_member ON public.support_tickets;
CREATE POLICY support_tickets_insert_member
    ON public.support_tickets FOR INSERT TO authenticated
    WITH CHECK ((SELECT private.has_business_role(business_id, NULL)) AND created_by = (SELECT auth.uid()));

DROP POLICY IF EXISTS support_tickets_update_staff ON public.support_tickets;
CREATE POLICY support_tickets_update_staff
    ON public.support_tickets FOR UPDATE TO authenticated
    USING ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])))
    WITH CHECK ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])));

DROP POLICY IF EXISTS support_ticket_messages_select_member ON public.support_ticket_messages;
CREATE POLICY support_ticket_messages_select_member
    ON public.support_ticket_messages FOR SELECT TO authenticated
    USING (EXISTS (SELECT 1 FROM public.support_tickets t
                   WHERE t.id = ticket_id
                     AND (SELECT private.has_business_role(t.business_id, NULL))));

DROP POLICY IF EXISTS support_ticket_messages_insert_member ON public.support_ticket_messages;
CREATE POLICY support_ticket_messages_insert_member
    ON public.support_ticket_messages FOR INSERT TO authenticated
    WITH CHECK (sender_id = (SELECT auth.uid()) AND EXISTS (
        SELECT 1 FROM public.support_tickets t
        WHERE t.id = ticket_id AND (SELECT private.has_business_role(t.business_id, NULL))));
