-- E13.1 / SCRUM-305: cấu hình widget đánh giá nhúng.
-- Bảng đã tồn tại trên Supabase CX-SHIELD; migration này giúp cài đặt mới có cùng schema.
DO $$ BEGIN
  CREATE TYPE public.widget_layout AS ENUM ('CAROUSEL', 'GRID', 'BADGE', 'LIST');
EXCEPTION WHEN duplicate_object THEN NULL;
END $$;

CREATE TABLE IF NOT EXISTS public.review_widgets (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  business_id uuid NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
  branch_id uuid REFERENCES public.branches(id) ON DELETE CASCADE,
  layout public.widget_layout NOT NULL DEFAULT 'CAROUSEL',
  min_rating integer NOT NULL DEFAULT 4 CHECK (min_rating BETWEEN 1 AND 5),
  embed_token text NOT NULL UNIQUE,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS google_reviews_widget_lookup_idx
  ON public.google_reviews (business_id, branch_id, rating, review_time DESC);

ALTER TABLE public.review_widgets ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.review_widgets FROM anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.review_widgets TO service_role;

COMMENT ON TABLE public.review_widgets IS
  'E13.1: cấu hình widget đánh giá công khai; API backend xác thực thành viên trước khi quản trị và dùng embed_token cho trang nhúng chỉ đọc.';
