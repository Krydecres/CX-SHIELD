-- ==============================================================================
-- SCRUM-470 / Jira E33.2: Checklist Thiết lập Ban đầu & Hướng dẫn Tương tác
-- Màn hình D6-05 — bảng onboarding_checklist_items
-- ==============================================================================

-- Đổi tên bảng cũ nếu tồn tại (giữ nguyên dữ liệu).
ALTER TABLE IF EXISTS public.onboarding_checklists RENAME TO onboarding_checklist_items;

CREATE TABLE IF NOT EXISTS public.onboarding_checklist_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    step_code TEXT NOT NULL,
    title TEXT NOT NULL,
    description TEXT,
    screen_code TEXT,
    target_path TEXT,
    target_label TEXT,
    position INTEGER NOT NULL DEFAULT 0,
    required BOOLEAN NOT NULL DEFAULT TRUE,
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMPTZ,
    skipped_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_onboarding_checklist_items_business_step UNIQUE (business_id, step_code)
);

CREATE INDEX IF NOT EXISTS idx_onboarding_checklist_items_business
    ON public.onboarding_checklist_items (business_id, position);

ALTER TABLE public.onboarding_checklist_items ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS onboarding_checklist_items_select_member ON public.onboarding_checklist_items;
CREATE POLICY onboarding_checklist_items_select_member
    ON public.onboarding_checklist_items FOR SELECT TO authenticated
    USING ((SELECT private.has_business_role(business_id, NULL)));

DROP POLICY IF EXISTS onboarding_checklist_items_manage_owner ON public.onboarding_checklist_items;
CREATE POLICY onboarding_checklist_items_manage_owner
    ON public.onboarding_checklist_items FOR ALL TO authenticated
    USING ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])))
    WITH CHECK ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])));
