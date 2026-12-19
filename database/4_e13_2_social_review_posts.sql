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
-- Older installations created this table with only google_review_id/frame_template/ratio/image_url.
ALTER TABLE public.social_review_posts
    ADD COLUMN IF NOT EXISTS google_review_id uuid,
    ADD COLUMN IF NOT EXISTS business_id uuid REFERENCES public.businesses(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS branch_id uuid REFERENCES public.branches(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS review_id uuid REFERENCES public.google_reviews(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS created_by uuid REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS format text,
    ADD COLUMN IF NOT EXISTS template text NOT NULL DEFAULT 'CLASSIC',
    ADD COLUMN IF NOT EXISTS quote text,
    ADD COLUMN IF NOT EXISTS logo_url text,
    ADD COLUMN IF NOT EXISTS image_svg text;
UPDATE public.social_review_posts p SET
    review_id = COALESCE(p.review_id, p.google_review_id),
    branch_id = COALESCE(p.branch_id, r.branch_id),
    business_id = COALESCE(p.business_id, b.business_id),
    format = COALESCE(p.format, 'SQUARE'),
    quote = COALESCE(p.quote, ''),
    image_svg = COALESCE(p.image_svg, '')
FROM public.google_reviews r JOIN public.branches b ON b.id = r.branch_id
WHERE r.id = COALESCE(p.review_id, p.google_review_id);
ALTER TABLE public.social_review_posts
    ALTER COLUMN business_id SET NOT NULL,
    ALTER COLUMN branch_id SET NOT NULL,
    ALTER COLUMN review_id SET NOT NULL,
    ALTER COLUMN format SET NOT NULL,
    ALTER COLUMN quote SET NOT NULL,
    ALTER COLUMN image_svg SET NOT NULL;
CREATE INDEX IF NOT EXISTS idx_social_review_posts_branch_created
    ON public.social_review_posts (branch_id, created_at DESC);
ALTER TABLE public.social_review_posts ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.social_review_posts FROM anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.social_review_posts TO service_role;
COMMIT;
NOTIFY pgrst, 'reload schema';
