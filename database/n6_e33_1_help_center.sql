-- ==============================================================================
-- SCRUM-469 / Jira E33.1: Trung tâm Trợ giúp & Kho Tri thức theo Ngành
-- Màn hình W3-01
-- ==============================================================================

CREATE TABLE IF NOT EXISTS public.help_articles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug TEXT NOT NULL UNIQUE,
    title TEXT NOT NULL,
    category TEXT NOT NULL,
    body_markdown TEXT,
    content TEXT,
    is_published BOOLEAN NOT NULL DEFAULT FALSE,
    industry TEXT,
    screen_code TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_help_articles_published
    ON public.help_articles (is_published, category, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_help_articles_industry_screen
    ON public.help_articles (industry, screen_code);

ALTER TABLE public.help_articles ENABLE ROW LEVEL SECURITY;

-- Khách và người dùng đã đăng nhập chỉ đọc bài đã publish.
DROP POLICY IF EXISTS help_articles_public_read ON public.help_articles;
CREATE POLICY help_articles_public_read
    ON public.help_articles FOR SELECT
    TO anon, authenticated
    USING (is_published);

-- Quản trị nội dung đi qua service role của backend (bypass RLS).
