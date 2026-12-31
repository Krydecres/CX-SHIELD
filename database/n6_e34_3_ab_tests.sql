-- SCRUM-490 (E34.3 / D6-09): A/B Test Nội dung Phễu & Đo Tỷ lệ Chuyển đổi từng Phiên bản
-- Bảng CSDL: ab_tests, ab_test_variants

CREATE TABLE IF NOT EXISTS public.ab_tests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches(id) ON DELETE SET NULL,
    name TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'RUNNING' CHECK (status IN ('RUNNING', 'PAUSED', 'CONCLUDED')),
    winner_variant_key TEXT CHECK (winner_variant_key IS NULL OR winner_variant_key IN ('A', 'B')),
    created_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    concluded_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.ab_test_variants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    test_id UUID NOT NULL REFERENCES public.ab_tests(id) ON DELETE CASCADE,
    variant_key TEXT NOT NULL CHECK (variant_key IN ('A', 'B')),
    traffic_weight INTEGER NOT NULL DEFAULT 50 CHECK (traffic_weight BETWEEN 10 AND 90),
    headline_text TEXT NOT NULL,
    cta_text TEXT NOT NULL,
    banner_image_url TEXT,
    button_position TEXT NOT NULL DEFAULT 'BOTTOM' CHECK (
        button_position IN ('TOP', 'BOTTOM', 'STICKY_BOTTOM')
    ),
    impressions INTEGER NOT NULL DEFAULT 0 CHECK (impressions >= 0),
    survey_completions INTEGER NOT NULL DEFAULT 0 CHECK (survey_completions >= 0),
    google_clicks INTEGER NOT NULL DEFAULT 0 CHECK (google_clicks >= 0),
    UNIQUE (test_id, variant_key)
);

CREATE INDEX IF NOT EXISTS idx_ab_tests_business_status
    ON public.ab_tests (business_id, status);

CREATE INDEX IF NOT EXISTS idx_ab_test_variants_test
    ON public.ab_test_variants (test_id, variant_key);

ALTER TABLE public.ab_tests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ab_test_variants ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS ab_tests_select_member ON public.ab_tests;
CREATE POLICY ab_tests_select_member ON public.ab_tests
    FOR SELECT
    USING (
        status = 'RUNNING' OR EXISTS (
            SELECT 1 FROM public.memberships m
            WHERE m.business_id = ab_tests.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
        )
    );

DROP POLICY IF EXISTS ab_tests_manage_owner_manager ON public.ab_tests;
CREATE POLICY ab_tests_manage_owner_manager ON public.ab_tests
    FOR ALL
    USING (
        EXISTS (
            SELECT 1 FROM public.memberships m
            JOIN public.roles r ON r.id = m.role_id
            WHERE m.business_id = ab_tests.business_id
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
            WHERE m.business_id = ab_tests.business_id
              AND m.user_id = auth.uid()
              AND m.status = 'ACTIVE'
              AND m.deleted_at IS NULL
              AND r.name IN ('OWNER', 'BRANCH_MANAGER')
        )
    );

DROP POLICY IF EXISTS ab_test_variants_select_all ON public.ab_test_variants;
CREATE POLICY ab_test_variants_select_all ON public.ab_test_variants
    FOR SELECT USING (TRUE);
