-- SCRUM-306 / E13.2: lưu ảnh trích dẫn đánh giá dùng để chia sẻ lên mạng xã hội.
BEGIN;
CREATE TABLE IF NOT EXISTS public.social_review_posts (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id uuid NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    branch_id uuid NOT NULL REFERENCES public.branches(id) ON DELETE CASCADE,
    review_id uuid NOT NULL REFERENCES public.google_reviews(id) ON DELETE CASCADE,
    created_by uuid REFERENCES public.users(id) ON DELETE SET NULL,
    format text NOT NULL CHECK (format IN ('SQUARE', 'STORY')),
    template text NOT NULL DEFAULT 'CLASSIC' CHECK (template IN ('CLASSIC', 'DARK', 'MINIMAL')),
    quote text NOT NULL CHECK (char_length(quote) <= 1200),
    logo_url text,
    image_svg text NOT NULL CHECK (char_length(image_svg) <= 100000),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT social_review_posts_branch_review_fk UNIQUE (branch_id, id)
);
CREATE INDEX IF NOT EXISTS idx_social_review_posts_branch_created
    ON public.social_review_posts (branch_id, created_at DESC);
ALTER TABLE public.social_review_posts ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.social_review_posts FROM anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.social_review_posts TO service_role;
COMMIT;
NOTIFY pgrst, 'reload schema';
