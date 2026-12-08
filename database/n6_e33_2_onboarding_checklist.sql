-- ==============================================================================
-- SCRUM-470 / Jira E33.2: Checklist Thiết lập Ban đầu & Hướng dẫn Tương tác
-- Màn hình D3-18
-- ==============================================================================

CREATE TABLE IF NOT EXISTS public.onboarding_checklists (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    step_code TEXT NOT NULL,
    title TEXT NOT NULL,
    description TEXT,
    screen_code TEXT,
    position INTEGER NOT NULL DEFAULT 0,
    required BOOLEAN NOT NULL DEFAULT TRUE,
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMPTZ,
    skipped_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_onboarding_checklists_business_step UNIQUE (business_id, step_code)
);

CREATE INDEX IF NOT EXISTS idx_onboarding_checklists_business
    ON public.onboarding_checklists (business_id, position);

ALTER TABLE public.onboarding_checklists ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS onboarding_checklists_select_member ON public.onboarding_checklists;
CREATE POLICY onboarding_checklists_select_member
    ON public.onboarding_checklists FOR SELECT TO authenticated
    USING ((SELECT private.has_business_role(business_id, NULL)));

DROP POLICY IF EXISTS onboarding_checklists_manage_owner ON public.onboarding_checklists;
CREATE POLICY onboarding_checklists_manage_owner
    ON public.onboarding_checklists FOR ALL TO authenticated
    USING ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])))
    WITH CHECK ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])));
