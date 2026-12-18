-- SCRUM-488 (E34.1 / D6-07 & M6-01): Trình tạo Khảo sát Nhiều câu hỏi & Thư viện Mẫu theo Ngành
-- Bảng CSDL: survey_templates, survey_questions, survey_answers

CREATE TABLE IF NOT EXISTS public.survey_templates (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    description TEXT,
    industry TEXT NOT NULL DEFAULT 'CUSTOM' CHECK (
        industry IN ('DENTAL', 'SPA', 'FNB', 'HOTEL', 'CUSTOM')
    ),
    nps_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    nps_prompt TEXT NOT NULL DEFAULT 'Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè/người thân ở mức độ nào (0–10)?',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    response_count INTEGER NOT NULL DEFAULT 0 CHECK (response_count >= 0),
    created_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.survey_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id UUID NOT NULL REFERENCES public.survey_templates(id) ON DELETE CASCADE,
    sort_order INTEGER NOT NULL CHECK (sort_order >= 1),
    question_text TEXT NOT NULL,
    question_type TEXT NOT NULL CHECK (
        question_type IN ('SINGLE_CHOICE', 'MULTI_CHOICE', 'RATING_SCALE', 'TEXT')
    ),
    options_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    scale_min INTEGER NOT NULL DEFAULT 1,
    scale_max INTEGER NOT NULL DEFAULT 5,
    is_required BOOLEAN NOT NULL DEFAULT TRUE,
    condition_question_order INTEGER,
    condition_operator TEXT CHECK (
        condition_operator IS NULL OR condition_operator IN ('EQUALS', 'CONTAINS', 'LTE', 'GTE')
    ),
    condition_value TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.survey_answers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id UUID NOT NULL REFERENCES public.survey_templates(id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches(id) ON DELETE SET NULL,
    respondent_name TEXT,
    respondent_phone TEXT,
    nps_score INTEGER CHECK (nps_score IS NULL OR (nps_score >= 0 AND nps_score <= 10)),
    answers_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_survey_templates_business
    ON public.survey_templates (business_id, is_active);

CREATE INDEX IF NOT EXISTS idx_survey_questions_template
    ON public.survey_questions (template_id, sort_order);

CREATE INDEX IF NOT EXISTS idx_survey_answers_template
    ON public.survey_answers (template_id, submitted_at DESC);

ALTER TABLE public.survey_templates ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.survey_questions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.survey_answers ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS survey_templates_select_member ON public.survey_templates;
CREATE POLICY survey_templates_select_member ON public.survey_templates
    FOR SELECT
    USING (
        is_active = TRUE OR EXISTS (
            SELECT 1 FROM public.memberships m
            WHERE m.business_id = survey_templates.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
        )
    );

DROP POLICY IF EXISTS survey_templates_manage_owner_manager ON public.survey_templates;
CREATE POLICY survey_templates_manage_owner_manager ON public.survey_templates
    FOR ALL
    USING (
        EXISTS (
            SELECT 1 FROM public.memberships m
            JOIN public.roles r ON r.id = m.role_id
            WHERE m.business_id = survey_templates.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
              AND r.name IN ('OWNER', 'BRANCH_MANAGER')
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.memberships m
            JOIN public.roles r ON r.id = m.role_id
            WHERE m.business_id = survey_templates.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
              AND r.name IN ('OWNER', 'BRANCH_MANAGER')
        )
    );

DROP POLICY IF EXISTS survey_questions_select_all ON public.survey_questions;
CREATE POLICY survey_questions_select_all ON public.survey_questions
    FOR SELECT USING (TRUE);

DROP POLICY IF EXISTS survey_answers_insert_public ON public.survey_answers;
CREATE POLICY survey_answers_insert_public ON public.survey_answers
    FOR INSERT WITH CHECK (TRUE);

DROP POLICY IF EXISTS survey_answers_select_member ON public.survey_answers;
CREATE POLICY survey_answers_select_member ON public.survey_answers
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.memberships m
            WHERE m.business_id = survey_answers.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
        )
    );
