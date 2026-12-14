-- ==============================================================================
-- File: database/n6_e35_mobile_app.sql
-- EPIC 35 — Ứng dụng Di động & Trung tâm Thông báo Đẩy
--   E35.1 / SCRUM-475 · M6-02  Ứng dụng di động đa nền tảng (iOS / Android)
--
-- Phạm vi file này chỉ là phần CSDL mà E35.1 cần thêm:
--   1. push_devices: định danh thiết bị (device_id) để một máy cài lại app không
--      sinh thêm dòng mới, và cho phép đăng ký thiết bị trước khi có push token FCM.
--   2. push_devices: thu hồi mềm (revoked_at) khi người dùng đăng xuất hoặc tắt nhận tin.
--
-- Không tạo bảng google_reviews / review_replies / reply_templates ở đây:
-- ba bảng đó thuộc E12.1–E12.2 của Người 4. API hộp thư đánh giá (D4-07) đọc
-- phòng thủ và trả về trạng thái "chưa kết nối" cho tới khi E12.1 được triển khai.
--
-- Chạy sau: n6_e32_account_security.sql (bảng push_devices được tạo ở đó).
-- Idempotent: chạy lại nhiều lần không lỗi, không mất dữ liệu.
-- ==============================================================================

BEGIN;

DO $$
BEGIN
    IF to_regclass('public.push_devices') IS NULL THEN
        RAISE NOTICE 'push_devices chưa tồn tại — hãy chạy n6_e32_account_security.sql trước.';
        RETURN;
    END IF;

    -- Mã cài đặt do app sinh ra và lưu cục bộ; ổn định qua các lần đăng nhập.
    ALTER TABLE public.push_devices
        ADD COLUMN IF NOT EXISTS device_id TEXT;

    -- Đăng xuất / tắt nhận tin: giữ dòng lại để còn đối soát, chỉ đánh dấu thu hồi.
    ALTER TABLE public.push_devices
        ADD COLUMN IF NOT EXISTS revoked_at TIMESTAMPTZ;

    -- Thiết bị có thể đăng ký trước khi E35.2 cấp push token FCM.
    ALTER TABLE public.push_devices
        ALTER COLUMN push_token DROP NOT NULL;

    -- Một thiết bị chỉ có một dòng còn hiệu lực cho mỗi người dùng.
    EXECUTE 'CREATE UNIQUE INDEX IF NOT EXISTS uq_push_devices_user_device
             ON public.push_devices (user_id, device_id)
             WHERE device_id IS NOT NULL';

    -- Truy vấn nóng: thiết bị đang hoạt động của một người dùng.
    EXECUTE 'CREATE INDEX IF NOT EXISTS idx_push_devices_active
             ON public.push_devices (user_id, last_active_at DESC)
             WHERE revoked_at IS NULL';
END $$;

COMMENT ON COLUMN public.push_devices.device_id IS
    'E35.1: mã cài đặt do app sinh (UUID), ổn định qua các lần đăng nhập trên cùng thiết bị.';
COMMENT ON COLUMN public.push_devices.revoked_at IS
    'E35.1: thời điểm thu hồi thiết bị (đăng xuất hoặc tắt nhận thông báo). NULL = còn hiệu lực.';

COMMIT;

-- Buộc PostgREST nạp lại schema để API thấy ngay cột mới.
NOTIFY pgrst, 'reload schema';
