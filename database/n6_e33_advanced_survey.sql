-- ==============================================================================
-- EPIC 33: Khảo sát Nâng cao & Đo lường NPS
-- Màn hình: D1-01 (trình tạo khảo sát), D1-02 (NPS), D1-03 (A/B test)
-- Stories: E33.1, E33.2, E33.3
-- ==============================================================================

-- E33.1 — Mẫu khảo sát (có sẵn theo ngành + do cơ sở tự tạo)
CREATE TABLE IF NOT EXISTS public.survey_templates (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID REFERENCES public.businesses(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    display_name TEXT NOT NULL,
    description TEXT,
    industry TEXT,
    is_system BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_survey_templates_business_name UNIQUE (business_id, name)
);

-- is_system = true có business_id = NULL; mỗi ngành chỉ có một mẫu hệ thống.
CREATE UNIQUE INDEX IF NOT EXISTS uq_survey_templates_system_industry
    ON public.survey_templates (industry)
    WHERE is_system;

-- E33.1/E33.2 — Câu hỏi: single, multiple, scale, text, nps
CREATE TABLE IF NOT EXISTS public.survey_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    template_id UUID NOT NULL REFERENCES public.survey_templates(id) ON DELETE CASCADE,
    position INTEGER NOT NULL DEFAULT 0,
    type TEXT NOT NULL CHECK (type IN ('SINGLE', 'MULTIPLE', 'SCALE', 'TEXT', 'NPS')),
    name TEXT NOT NULL,
    label TEXT,
    options JSONB NOT NULL DEFAULT '[]'::jsonb,
    required BOOLEAN NOT NULL DEFAULT FALSE,
    logic JSONB,
    min_value INTEGER,
    max_value INTEGER,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_survey_questions_template_position
    ON public.survey_questions (template_id, position);

-- E33.1/E33.2 — Câu trả lời cho từng câu hỏi trong một phiên khảo sát
CREATE TABLE IF NOT EXISTS public.survey_answers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES public.survey_sessions(id) ON DELETE CASCADE,
    question_id UUID NOT NULL REFERENCES public.survey_questions(id) ON DELETE CASCADE,
    answer_text TEXT,
    value_number NUMERIC,
    value_options TEXT[] NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_survey_answers_session_question UNIQUE (session_id, question_id)
);

CREATE INDEX IF NOT EXISTS idx_survey_answers_session ON public.survey_answers (session_id);
CREATE INDEX IF NOT EXISTS idx_survey_answers_question ON public.survey_answers (question_id);

-- E33.2 — NPS 0-10, phân nhóm Promoter/Passive/Detractor
CREATE TABLE IF NOT EXISTS public.nps_responses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES public.survey_sessions(id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches(id) ON DELETE SET NULL,
    score INTEGER NOT NULL CHECK (score BETWEEN 0 AND 10),
    nps_group TEXT NOT NULL CHECK (nps_group IN ('PROMOTER', 'PASSIVE', 'DETRACTOR')),
    responded_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_nps_responses_session UNIQUE (session_id)
);

CREATE INDEX IF NOT EXISTS idx_nps_responses_business_date
    ON public.nps_responses (business_id, responded_at DESC);
CREATE INDEX IF NOT EXISTS idx_nps_responses_branch_date
    ON public.nps_responses (branch_id, responded_at DESC);

-- E33.3 — A/B test nội dung phễu
CREATE TABLE IF NOT EXISTS public.ai_tests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'RUNNING', 'ENDED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.ai_test_variants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ai_test_id UUID NOT NULL REFERENCES public.ai_tests(id) ON DELETE CASCADE,
    label TEXT NOT NULL,
    name TEXT NOT NULL,
    title TEXT,
    description TEXT,
    traffic_percent INTEGER NOT NULL DEFAULT 50 CHECK (traffic_percent BETWEEN 0 AND 100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_test_variants_label UNIQUE (ai_test_id, label)
);

CREATE INDEX IF NOT EXISTS idx_ai_test_variants_test ON public.ai_test_variants (ai_test_id);

-- Gắn mỗi phiên khảo sát với mẫu và biến thể A/B đang chạy.
ALTER TABLE public.survey_sessions
    ADD COLUMN IF NOT EXISTS template_id UUID REFERENCES public.survey_templates(id) ON DELETE SET NULL;
ALTER TABLE public.survey_sessions
    ADD COLUMN IF NOT EXISTS variant_id UUID REFERENCES public.ai_test_variants(id) ON DELETE SET NULL;

-- RLS: backend dùng service role để ghi từ luồng khách; người dùng đọc theo cơ sở.
ALTER TABLE public.survey_templates ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.survey_questions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.survey_answers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.nps_responses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ai_tests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ai_test_variants ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS survey_templates_select_member ON public.survey_templates;
CREATE POLICY survey_templates_select_member
    ON public.survey_templates FOR SELECT TO authenticated
    USING (is_system OR (SELECT private.has_business_role(business_id, NULL)));

DROP POLICY IF EXISTS survey_templates_manage_owner ON public.survey_templates;
CREATE POLICY survey_templates_manage_owner
    ON public.survey_templates FOR ALL TO authenticated
    USING ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])))
    WITH CHECK ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])));

DROP POLICY IF EXISTS survey_questions_select_member ON public.survey_questions;
CREATE POLICY survey_questions_select_member
    ON public.survey_questions FOR SELECT TO authenticated
    USING (EXISTS (SELECT 1 FROM public.survey_templates t
                   WHERE t.id = template_id
                     AND (t.is_system OR (SELECT private.has_business_role(t.business_id, NULL)))));

DROP POLICY IF EXISTS nps_responses_select_member ON public.nps_responses;
CREATE POLICY nps_responses_select_member
    ON public.nps_responses FOR SELECT TO authenticated
    USING ((SELECT private.has_business_role(business_id, NULL)));

DROP POLICY IF EXISTS ai_tests_select_member ON public.ai_tests;
CREATE POLICY ai_tests_select_member
    ON public.ai_tests FOR SELECT TO authenticated
    USING ((SELECT private.has_business_role(business_id, NULL)));

DROP POLICY IF EXISTS ai_tests_manage_owner ON public.ai_tests;
CREATE POLICY ai_tests_manage_owner
    ON public.ai_tests FOR ALL TO authenticated
    USING ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])))
    WITH CHECK ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])));

DROP POLICY IF EXISTS ai_test_variants_select_member ON public.ai_test_variants;
CREATE POLICY ai_test_variants_select_member
    ON public.ai_test_variants FOR SELECT TO authenticated
    USING (EXISTS (SELECT 1 FROM public.ai_tests t WHERE t.id = ai_test_id
                   AND (SELECT private.has_business_role(t.business_id, NULL))));
