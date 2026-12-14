-- ==============================================================================
-- SCRUM-165 — [E18.2] Quy trình xử lý sự cố đa tầng, phân công & nhật ký tiến độ
--
-- Bảng incident_tickets / ticket_logs đã có trong scheme.sql. File này chỉ bổ
-- sung phần còn thiếu để backend gửi được thông báo trong ứng dụng (in-app)
-- cho nhân sự được phân công xử lý khiếu nại:
--   notifications.user_id — người nhận thông báo (nhân sự được phân công)
--   notifications.type    — loại thông báo (COMPLAINT_ASSIGNED, COMPLAINT_ESCALATED…)
--   notifications.title   — tiêu đề ngắn hiển thị ở hộp thông báo
--   channel_id            — cho phép NULL vì thông báo trong ứng dụng không đi qua kênh cảnh báo
-- Idempotent.
-- ==============================================================================

BEGIN;

ALTER TABLE public.notifications
    ADD COLUMN IF NOT EXISTS user_id uuid REFERENCES public.users(id),
    ADD COLUMN IF NOT EXISTS type text NOT NULL DEFAULT 'ALERT',
    ADD COLUMN IF NOT EXISTS title text;

ALTER TABLE public.notifications
    ALTER COLUMN channel_id DROP NOT NULL;

CREATE INDEX IF NOT EXISTS idx_notifications_user_created
    ON public.notifications (user_id, created_at DESC);

COMMIT;

NOTIFY pgrst, 'reload schema';
