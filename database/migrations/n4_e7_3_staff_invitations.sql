-- Migration: n4_e7_3_staff_invitations (SCRUM-624 / E7.3)
-- Lưu lời mời nhân sự qua email đối với tài khoản chưa đăng ký.

CREATE TABLE IF NOT EXISTS public.staff_invitations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    email TEXT NOT NULL,
    role_id UUID NOT NULL REFERENCES public.roles(id) ON DELETE CASCADE,
    branch_ids UUID[] NOT NULL DEFAULT '{}',
    staff_code VARCHAR(50),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'CANCELLED')),
    invited_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    accepted_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_staff_invitations_pending
    ON public.staff_invitations (business_id, lower(email))
    WHERE status = 'PENDING';

CREATE INDEX IF NOT EXISTS idx_staff_invitations_email
    ON public.staff_invitations (lower(email), status);

ALTER TABLE public.staff_invitations ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS staff_invitations_owner_manage ON public.staff_invitations;
CREATE POLICY staff_invitations_owner_manage
    ON public.staff_invitations
    FOR ALL
    TO authenticated
    USING (private.has_business_role(business_id, array['OWNER']))
    WITH CHECK (private.has_business_role(business_id, array['OWNER']));

DROP POLICY IF EXISTS staff_invitations_member_read ON public.staff_invitations;
CREATE POLICY staff_invitations_member_read
    ON public.staff_invitations
    FOR SELECT
    TO authenticated
    USING (private.has_business_role(business_id, NULL));
