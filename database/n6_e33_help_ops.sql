-- ==============================================================================
-- N6 — EPIC 33: TRUNG TÂM TRỢ GIÚP, CHECKLIST & TICKET HỖ TRỢ
--
-- Jira:
--   D6-04  Trung tâm trợ giúp & kho tri thức theo ngành
--   D6-05  Checklist thiết lập ban đầu & hướng dẫn tương tác
--   D6-06  Yêu cầu hỗ trợ (ticket) & theo dõi SLA
--   PLATFORM_ADMIN  Hạ tầng quyền vận hành dùng chung E36.1 / E36.2 / E36.3
--
-- Gộp từ:
--   n6_e33_1_help_center.sql, n6_e33_2_onboarding_checklist.sql,
--   n6_e33_2_checklist_guidance.sql, n6_e33_3_support_tickets.sql,
--   n6_e33_3_ticket_attachments.sql, n6_e33_jira_alignment.sql
--
-- Chạy được nhiều lần (idempotent), an toàn cho database mới và database
-- còn dùng tên bảng cũ (onboarding_checklists, ticket_messages).
-- ==============================================================================

BEGIN;

-- ==============================================================================
-- 1. D6-04 — TRUNG TÂM TRỢ GIÚP & KHO TRI THỨC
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
    video_url TEXT,
    video_title TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Bổ sung cột cho database đã tạo bảng từ phiên bản trước.
ALTER TABLE public.help_articles
    ADD COLUMN IF NOT EXISTS content TEXT,
    ADD COLUMN IF NOT EXISTS is_published BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS industry TEXT,
    ADD COLUMN IF NOT EXISTS screen_code TEXT,
    ADD COLUMN IF NOT EXISTS video_url TEXT,
    ADD COLUMN IF NOT EXISTS video_title TEXT;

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

-- Quản trị nội dung đi qua service_role của backend (bypass RLS).

-- ==============================================================================
-- 2. D6-05 — CHECKLIST THIẾT LẬP BAN ĐẦU
-- ==============================================================================

-- Đổi tên bảng cũ nếu có, chỉ khi bảng mới chưa tồn tại (giữ nguyên dữ liệu).
DO $$
BEGIN
    IF to_regclass('public.onboarding_checklists') IS NOT NULL
       AND to_regclass('public.onboarding_checklist_items') IS NULL THEN
        ALTER TABLE public.onboarding_checklists RENAME TO onboarding_checklist_items;
    END IF;
END $$;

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

-- Hướng dẫn tương tác: mở đúng màn hình và đúng nút cần bấm.
ALTER TABLE public.onboarding_checklist_items
    ADD COLUMN IF NOT EXISTS target_path TEXT,
    ADD COLUMN IF NOT EXISTS target_label TEXT;

-- Dọn index/policy của tên bảng cũ sau khi rename (tránh trùng lặp).
DROP INDEX IF EXISTS public.idx_onboarding_checklists_business;
DROP POLICY IF EXISTS onboarding_checklists_select_member ON public.onboarding_checklist_items;
DROP POLICY IF EXISTS onboarding_checklists_manage_owner ON public.onboarding_checklist_items;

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

-- ==============================================================================
-- 3. D6-06 — TICKET HỖ TRỢ & SLA
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.support_tickets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    created_by UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    ticket_type TEXT NOT NULL CHECK (ticket_type IN ('TECHNICAL', 'BILLING', 'ACCOUNT', 'FEATURE', 'OTHER')),
    severity TEXT NOT NULL DEFAULT 'NORMAL' CHECK (severity IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    attachment_urls TEXT[] NOT NULL DEFAULT '{}',
    status TEXT NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'WAITING', 'RESOLVED', 'CLOSED')),
    assigned_to UUID REFERENCES public.users(id) ON DELETE SET NULL,
    sla_due_at TIMESTAMPTZ NOT NULL,
    first_response_at TIMESTAMPTZ,
    resolved_at TIMESTAMPTZ,
    closed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_support_tickets_business_status
    ON public.support_tickets (business_id, status, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_support_tickets_sla
    ON public.support_tickets (status, sla_due_at);

-- Đổi tên bảng tin nhắn cũ nếu có, chỉ khi bảng mới chưa tồn tại.
DO $$
BEGIN
    IF to_regclass('public.ticket_messages') IS NOT NULL
       AND to_regclass('public.support_ticket_messages') IS NULL THEN
        ALTER TABLE public.ticket_messages RENAME TO support_ticket_messages;
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS public.support_ticket_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id UUID NOT NULL REFERENCES public.support_tickets(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.users(id) ON DELETE RESTRICT,
    sender_type TEXT NOT NULL CHECK (sender_type IN ('CUSTOMER', 'STAFF', 'SYSTEM')),
    content TEXT NOT NULL,
    attachment_url TEXT,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Dọn index/policy của tên bảng cũ sau khi rename.
DROP INDEX IF EXISTS public.idx_ticket_messages_ticket;
DROP POLICY IF EXISTS ticket_messages_select_member ON public.support_ticket_messages;
DROP POLICY IF EXISTS ticket_messages_insert_member ON public.support_ticket_messages;

CREATE INDEX IF NOT EXISTS idx_support_ticket_messages_ticket
    ON public.support_ticket_messages (ticket_id, sent_at);

ALTER TABLE public.support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_ticket_messages ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS support_tickets_select_member ON public.support_tickets;
CREATE POLICY support_tickets_select_member
    ON public.support_tickets FOR SELECT TO authenticated
    USING ((SELECT private.has_business_role(business_id, NULL)));

DROP POLICY IF EXISTS support_tickets_insert_member ON public.support_tickets;
CREATE POLICY support_tickets_insert_member
    ON public.support_tickets FOR INSERT TO authenticated
    WITH CHECK ((SELECT private.has_business_role(business_id, NULL)) AND created_by = (SELECT auth.uid()));

DROP POLICY IF EXISTS support_tickets_update_staff ON public.support_tickets;
CREATE POLICY support_tickets_update_staff
    ON public.support_tickets FOR UPDATE TO authenticated
    USING ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])))
    WITH CHECK ((SELECT private.has_business_role(business_id, ARRAY['OWNER'])));

DROP POLICY IF EXISTS support_ticket_messages_select_member ON public.support_ticket_messages;
CREATE POLICY support_ticket_messages_select_member
    ON public.support_ticket_messages FOR SELECT TO authenticated
    USING (EXISTS (SELECT 1 FROM public.support_tickets t
                   WHERE t.id = ticket_id
                     AND (SELECT private.has_business_role(t.business_id, NULL))));

DROP POLICY IF EXISTS support_ticket_messages_insert_member ON public.support_ticket_messages;
CREATE POLICY support_ticket_messages_insert_member
    ON public.support_ticket_messages FOR INSERT TO authenticated
    WITH CHECK (sender_id = (SELECT auth.uid()) AND EXISTS (
        SELECT 1 FROM public.support_tickets t
        WHERE t.id = ticket_id AND (SELECT private.has_business_role(t.business_id, NULL))));

-- ==============================================================================
-- 4. D6-06 — ẢNH CHỤP MÀN HÌNH ĐÍNH KÈM TICKET
-- ==============================================================================
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'ticket-attachments',
    'ticket-attachments',
    TRUE,
    5242880,
    ARRAY['image/png', 'image/jpeg', 'image/webp']
)
ON CONFLICT (id) DO UPDATE SET
    public = TRUE,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS ticket_attachments_upload ON storage.objects;
CREATE POLICY ticket_attachments_upload
    ON storage.objects FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'ticket-attachments');

DROP POLICY IF EXISTS ticket_attachments_read ON storage.objects;
CREATE POLICY ticket_attachments_read
    ON storage.objects FOR SELECT TO anon, authenticated
    USING (bucket_id = 'ticket-attachments');

DROP POLICY IF EXISTS ticket_attachments_delete_own ON storage.objects;
CREATE POLICY ticket_attachments_delete_own
    ON storage.objects FOR DELETE TO authenticated
    USING (bucket_id = 'ticket-attachments' AND owner::text = (SELECT auth.uid()::text));

-- ==============================================================================
-- 5. HẠ TẦNG QUYỀN PLATFORM_ADMIN DÙNG CHUNG (E36.1 / E36.2 / E36.3)
-- ==============================================================================
CREATE TABLE IF NOT EXISTS public.platform_admins (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'PLATFORM_ADMIN' CHECK (role = 'PLATFORM_ADMIN'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.platform_admins ENABLE ROW LEVEL SECURITY;

-- Không tạo policy: chỉ backend dùng service_role được đọc.
-- Cấp quyền thủ công cho một tài khoản vận hành:
--   INSERT INTO public.platform_admins (user_id)
--   SELECT id FROM public.users WHERE email = 'ops@example.com'
--   ON CONFLICT (user_id) DO NOTHING;

-- ==============================================================================
-- 6. DỮ LIỆU MẪU CHO NGÀNH "CÀ PHÊ & ĐỒ UỐNG"
-- Giúp chủ quán thấy đúng ngành của mình trong Trung tâm trợ giúp (D6-04).
-- ==============================================================================
INSERT INTO public.help_articles
    (slug, title, category, body_markdown, content, industry, screen_code, is_published, video_url, video_title)
VALUES
    ('cai-dat-google-place-cho-quan-ca-phe',
     'Cài đặt Google Place ID cho quán cà phê',
     'Khởi tạo',
     '## Google Place ID\nVào D3-05, dán Place ID của quán.',
     'Mở Cài đặt cơ sở → Google Place → dán Place ID lấy từ Google Business Profile, rồi bấm Lưu.',
     'Cà phê & đồ uống', 'D3-05', TRUE,
     'https://www.youtube.com/watch?v=xF0BcfLSpgM', 'Xem cách lấy Place ID (2 phút)'),
    ('quet-ma-qr-ban-ca-phe',
     'Cách đặt mã QR trên bàn quán cà phê',
     'Khởi tạo',
     '## Mã QR\nTạo bàn tại D3-09 rồi in mã QR dán bàn.',
     'Vào Quản lý bàn → thêm bàn → chọn In mã QR. Dán mã tại bàn để khách quét và đánh giá.',
     'Cà phê & đồ uống', 'D3-09', TRUE,
     'https://www.youtube.com/watch?v=aKSzKt4d5_s', 'Xem cách tạo mã QR đánh giá (1 phút)'),
    ('cau-hinh-khuyen-mai-ca-phe',
     'Cấu hình ưu đãi cho khách quay lại',
     'Vận hành',
     '## Ưu đãi\nThiết lập voucher cho khách đánh giá 4-5 sao.',
     'Vào Promotions → tạo voucher giảm giá, gắn tự động cho phiên có đánh giá cao.',
     'Cà phê & đồ uống', 'D6-01', TRUE,
     NULL, NULL),
    ('xu-ly-danh-gia-xau-ca-phe',
     'Xử lý đánh giá 1-3 sao tại quán',
     'Vận hành',
     '## Khiếu nại\nXem cảnh báo và phản hồi trong D4-04.',
     'Vào Kênh cảnh báo để biết khách chưa hài lòng, sau đó mở Complaints để phản hồi trong ngày.',
     'Cà phê & đồ uống', 'D4-04', TRUE,
     NULL, NULL)
ON CONFLICT (slug) DO UPDATE SET
    title = EXCLUDED.title,
    category = EXCLUDED.category,
    body_markdown = EXCLUDED.body_markdown,
    content = EXCLUDED.content,
    industry = EXCLUDED.industry,
    screen_code = EXCLUDED.screen_code,
    is_published = EXCLUDED.is_published,
    video_url = EXCLUDED.video_url,
    video_title = EXCLUDED.video_title,
    updated_at = NOW();

COMMIT;

-- Buộc PostgREST nạp lại schema để API thấy ngay cột/bảng mới.
NOTIFY pgrst, 'reload schema';
