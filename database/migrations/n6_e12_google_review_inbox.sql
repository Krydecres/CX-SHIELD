-- ==============================================================================
-- SCRUM-155 / SCRUM-156 — [E12.1 & E12.2] Hộp thư đánh giá Google Maps
-- & thư viện mẫu trả lời chuẩn hóa
--
-- Tạo hai bảng còn thiếu mà ReviewInboxRepository đã đọc phòng thủ từ trước:
--   google_reviews — đánh giá Google được đồng bộ về từng chi nhánh
--   review_replies — phản hồi đã gửi cho từng đánh giá (kèm trạng thái đồng bộ
--                    lên Google: SYNCED / QUEUED_LOCAL)
-- Cột tên theo đúng ReviewInboxRepository hiện tại (author, content,
-- google_review_id, replied_by…) cộng thêm các cột nghiệp vụ của E12
-- (reviewer_name, comment, review_id, reply_text, replied_by_user_id,
-- sync_status) để cả hai phía đều dùng được.
-- Bảng reply_templates đã có trong scheme.sql với cột establishment_id/type;
-- bổ sung business_id/usage/is_active cho khớp TemplateRow của backend và
-- seed thư viện mẫu toàn cục bằng tiếng Việt.
-- Idempotent.
-- ==============================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS public.google_reviews (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id uuid REFERENCES public.businesses(id),
    branch_id uuid NOT NULL REFERENCES public.branches(id),
    external_review_id text NOT NULL,
    author text,
    reviewer_name text,
    rating integer NOT NULL CHECK (rating BETWEEN 1 AND 5),
    content text,
    comment text,
    review_time timestamptz NOT NULL DEFAULT now(),
    reply_status text NOT NULL DEFAULT 'PENDING',
    synced_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_google_reviews_branch_external UNIQUE (branch_id, external_review_id)
);

CREATE INDEX IF NOT EXISTS idx_google_reviews_branch_time
    ON public.google_reviews (branch_id, review_time DESC);

CREATE TABLE IF NOT EXISTS public.review_replies (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    google_review_id uuid NOT NULL REFERENCES public.google_reviews(id),
    review_id uuid REFERENCES public.google_reviews(id),
    template_id uuid,
    content text,
    reply_text text,
    replied_by text,
    replied_by_user_id uuid REFERENCES public.users(id),
    sync_status text NOT NULL DEFAULT 'QUEUED_LOCAL',
    replied_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_review_replies_review
    ON public.review_replies (google_review_id, replied_at DESC);

ALTER TABLE public.reply_templates
    ADD COLUMN IF NOT EXISTS business_id uuid REFERENCES public.businesses(id),
    ADD COLUMN IF NOT EXISTS usage text NOT NULL DEFAULT 'GENERAL',
    ADD COLUMN IF NOT EXISTS is_active boolean NOT NULL DEFAULT true;

ALTER TABLE public.google_reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.review_replies ENABLE ROW LEVEL SECURITY;

-- Thư viện mẫu toàn cục (business_id NULL): mọi cơ sở đều thấy và dùng được;
-- cơ sở có thể tự thêm mẫu riêng qua API POST /api/v1/reviews/templates.
INSERT INTO public.reply_templates (business_id, type, content, usage)
SELECT NULL, 'THANK_YOU',
       'Cảm ơn bạn đã dành thời gian đánh giá! Đội ngũ rất vui khi được phục vụ bạn và mong sớm gặp lại bạn trong những lần ghé tiếp theo.',
       'THANK_YOU'
WHERE NOT EXISTS (
    SELECT 1 FROM public.reply_templates
    WHERE business_id IS NULL AND usage = 'THANK_YOU');

INSERT INTO public.reply_templates (business_id, type, content, usage)
SELECT NULL, 'APOLOGY',
       'Xin lỗi bạn vì trải nghiệm chưa trọn vẹn. Chúng tôi đã ghi nhận góp ý và đang kiểm tra lại để khắc phục. Rất mong bạn cho cơ hội được phục vụ tốt hơn trong lần ghé tới!',
       'APOLOGY'
WHERE NOT EXISTS (
    SELECT 1 FROM public.reply_templates
    WHERE business_id IS NULL AND usage = 'APOLOGY');

INSERT INTO public.reply_templates (business_id, type, content, usage)
SELECT NULL, 'IMPROVEMENT',
       'Cảm ơn góp ý quý báu của bạn. Ý kiến của bạn giúp chúng tôi cải thiện chất lượng món ăn và cách phục vụ mỗi ngày. Trân trọng cảm ơn bạn!',
       'IMPROVEMENT'
WHERE NOT EXISTS (
    SELECT 1 FROM public.reply_templates
    WHERE business_id IS NULL AND usage = 'IMPROVEMENT');

COMMIT;

-- Buộc PostgREST nạp lại schema để API thấy ngay bảng/cột mới
-- (ReviewInboxService.isAvailable() sẽ chuyển sang true sau migration này).
NOTIFY pgrst, 'reload schema';
