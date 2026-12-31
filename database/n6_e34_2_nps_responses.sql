-- SCRUM-489 (E34.2 / D6-08 & M6-01): Đo lường Chỉ số NPS (0–10) song song Điểm sao CSAT
-- Bảng CSDL: nps_responses (+ nps_settings cho cấu hình bật/tắt câu hỏi NPS theo cơ sở)

CREATE TABLE IF NOT EXISTS public.nps_settings (
    business_id UUID PRIMARY KEY REFERENCES public.businesses(id) ON DELETE CASCADE,
    nps_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    question_prompt TEXT NOT NULL DEFAULT 'Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè hoặc đồng nghiệp ở mức độ nào (0–10)?',
    updated_by UUID,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.nps_responses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches(id) ON DELETE SET NULL,
    branch_name TEXT,
    customer_name TEXT,
    customer_phone TEXT,
    nps_score INTEGER NOT NULL CHECK (nps_score >= 0 AND nps_score <= 10),
    csat_rating INTEGER CHECK (csat_rating IS NULL OR (csat_rating >= 1 AND csat_rating <= 5)),
    segment TEXT NOT NULL CHECK (segment IN ('PROMOTER', 'PASSIVE', 'DETRACTOR')),
    comment_text TEXT,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_nps_responses_business_time
    ON public.nps_responses (business_id, submitted_at DESC);

CREATE INDEX IF NOT EXISTS idx_nps_responses_business_branch
    ON public.nps_responses (business_id, branch_id, segment);

ALTER TABLE public.nps_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.nps_responses ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS nps_settings_select_all ON public.nps_settings;
CREATE POLICY nps_settings_select_all ON public.nps_settings
    FOR SELECT USING (TRUE);

DROP POLICY IF EXISTS nps_settings_manage_owner_manager ON public.nps_settings;
CREATE POLICY nps_settings_manage_owner_manager ON public.nps_settings
    FOR ALL
    USING (
        EXISTS (
            SELECT 1 FROM public.memberships m
            JOIN public.roles r ON r.id = m.role_id
            WHERE m.business_id = nps_settings.business_id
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
            WHERE m.business_id = nps_settings.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
              AND r.name IN ('OWNER', 'BRANCH_MANAGER')
        )
    );

DROP POLICY IF EXISTS nps_responses_insert_public ON public.nps_responses;
CREATE POLICY nps_responses_insert_public ON public.nps_responses
    FOR INSERT WITH CHECK (TRUE);

DROP POLICY IF EXISTS nps_responses_select_member ON public.nps_responses;
CREATE POLICY nps_responses_select_member ON public.nps_responses
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.memberships m
            WHERE m.business_id = nps_responses.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
        )
    );
