-- ==============================================================================
-- Căn chỉnh EPIC 33 theo user story trên Jira
-- E33.1: D6-04 · help_articles (+ video ngắn)
-- E33.2: D6-05 · onboarding_checklist_items
-- E33.3: D6-06 · support_tickets, support_ticket_messages
-- Chạy được nhiều lần (idempotent).
-- ==============================================================================

-- 1. Đổi tên bảng cho đúng UML/Jira (giữ nguyên dữ liệu).
ALTER TABLE IF EXISTS public.onboarding_checklists RENAME TO onboarding_checklist_items;
ALTER TABLE IF EXISTS public.ticket_messages RENAME TO support_ticket_messages;

-- 2. Thêm video ngắn cho bài hướng dẫn (E33.1).
ALTER TABLE public.help_articles ADD COLUMN IF NOT EXISTS video_url TEXT;
ALTER TABLE public.help_articles ADD COLUMN IF NOT EXISTS video_title TEXT;

-- 3. Bài mẫu cho ngành "Cà phê & đồ uống" để chủ quán thấy đúng ngành của mình.
--    Điền video_url / video_title khi có video thật; để NULL nếu chưa có.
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
    ('xu ly-danh-gia-xau-ca-phe',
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
