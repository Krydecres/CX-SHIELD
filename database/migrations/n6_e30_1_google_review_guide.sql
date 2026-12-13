-- ==============================================================================
-- SCRUM-185 — [E30.1] Chỉ dẫn nhanh thao tác đánh giá trên Google Maps (M1-02)
--
-- Seed bài viết hướng dẫn từng bước vào public.help_articles (đã tạo ở
-- n6_e33_help_ops.sql), liên kết với mã màn hình M1_02 để Trung tâm trợ giúp
-- và nút "Chỉ dẫn nhanh" trên màn hình đánh giá Google cùng dùng một nội dung.
-- Idempotent: chạy lại nhiều lần không lỗi, không nhân bản bài viết.
-- ==============================================================================

BEGIN;

INSERT INTO public.help_articles
    (slug, title, category, body_markdown, content, industry, screen_code, is_published)
VALUES
    ('chi-dan-nhanh-thao-tac-danh-gia-google',
     'Chỉ dẫn nhanh thao tác đánh giá trên Google Maps',
     'Đánh giá Google',
     $md$## Chỉ dẫn nhanh thao tác đánh giá trên Google Maps

1. Bấm nút **Đăng Đánh Giá Lên Google Maps** trên màn hình M1-02. Câu gợi ý nhận xét sẽ tự động được sao chép vào bộ nhớ tạm của thiết bị.
2. Google Maps mở đúng trang đánh giá của cơ sở. Nếu được hỏi, hãy đăng nhập bằng tài khoản Google cá nhân.
3. Chọn số sao đánh giá (4–5 sao nếu hài lòng với trải nghiệm).
4. Dán câu gợi ý đã sao chép vào ô viết đánh giá, rồi chỉnh sửa thêm trải nghiệm thật của bạn nếu muốn.
5. Bấm **Gửi** (hoặc **Đăng**) để hoàn tất. Quay lại màn hình CX-SHIELD và bấm tiếp tục để nhận ưu đãi tri ân.

Lưu ý: Đánh giá phải tự nguyện và trung thực theo chính sách của Google; hệ thống không tự chọn sẵn số sao hay nội dung thay khách.$md$,
     '1. Bấm nút Đăng Đánh Giá Lên Google Maps trên màn hình M1-02 — câu gợi ý sẽ tự được sao chép. '
     || '2. Google Maps mở đúng trang của cơ sở; đăng nhập tài khoản Google nếu được hỏi. '
     || '3. Chọn số sao đánh giá (4–5 sao nếu hài lòng). '
     || '4. Dán câu gợi ý đã sao chép vào ô viết đánh giá và chỉnh sửa thêm trải nghiệm thật. '
     || '5. Bấm Gửi/Đăng để hoàn tất, rồi quay lại CX-SHIELD để nhận ưu đãi. '
     || 'Lưu ý: đánh giá phải tự nguyện, trung thực; hệ thống không chọn sẵn số sao thay khách.',
     NULL, 'M1_02', TRUE)
ON CONFLICT (slug) DO UPDATE SET
    title = EXCLUDED.title,
    category = EXCLUDED.category,
    body_markdown = EXCLUDED.body_markdown,
    content = EXCLUDED.content,
    screen_code = EXCLUDED.screen_code,
    is_published = TRUE,
    updated_at = NOW();

COMMIT;

-- Buộc PostgREST nạp lại schema để API thấy ngay dữ liệu mới.
NOTIFY pgrst, 'reload schema';
