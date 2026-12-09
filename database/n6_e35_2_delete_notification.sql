-- ==============================================================================
-- EPIC 35 · E35.2 (X6-01) — XOÁ MỘT THÔNG BÁO KHỎI HỘP THƯ
-- Người 6 – Bảo mật, trợ giúp & vận hành nền tảng
--
-- Bổ sung cho n6_e35_2_push_notifications.sql (đã chạy trên Supabase).
-- Dùng XOÁ MỀM thay vì DELETE thật vì:
--   · unique index uq_push_notifications_source + existsBySource() chặn mirror
--     tạo lại cùng một cảnh báo trong vòng 6 giờ; xoá thật sẽ làm mất dấu vết
--     này và thông báo đã xoá có thể tự "sống lại".
--   · giữ lại pushed_at/push_error để đối soát lịch sử đẩy.
--
-- Không đổi cột cũ, không đụng bảng của người khác, chạy lại nhiều lần không lỗi.
-- Chạy trên Supabase SQL Editor, xong reload schema (đã có NOTIFY ở cuối file).
-- ==============================================================================

BEGIN;

ALTER TABLE public.push_notifications
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

COMMENT ON COLUMN public.push_notifications.deleted_at IS
    'E35.2 — thời điểm người dùng xoá thông báo khỏi hộp thư. NULL = còn hiển thị.';

-- Hai index partial cũ cần kèm điều kiện deleted_at IS NULL để hộp thư và
-- hàng đợi đẩy không quét qua các dòng đã xoá.
DROP INDEX IF EXISTS idx_push_notifications_unread;
CREATE INDEX idx_push_notifications_unread
    ON public.push_notifications (user_id, created_at DESC)
    WHERE read_at IS NULL AND deleted_at IS NULL;

DROP INDEX IF EXISTS idx_push_notifications_pending_push;
CREATE INDEX idx_push_notifications_pending_push
    ON public.push_notifications (created_at)
    WHERE pushed_at IS NULL AND deleted_at IS NULL;

COMMIT;

NOTIFY pgrst, 'reload schema';
