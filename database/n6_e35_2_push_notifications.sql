-- ==============================================================================
-- EPIC 35 · E35.2 (X6-01) — THÔNG BÁO ĐẨY CÓ MỨC ƯU TIÊN & DEEP LINK
-- Người 6 – Bảo mật, trợ giúp & vận hành nền tảng
--
-- Bảng này là HỘP THƯ THÔNG BÁO của ứng dụng (mỗi dòng = một thông báo cho một
-- người dùng, hoặc một dòng phát chung cho cả cơ sở khi user_id IS NULL).
--
-- KHÔNG dùng chung bảng public.notifications của Người 4: bảng đó là NHẬT KÝ
-- GỬI THEO KÊNH (channel_id NOT NULL, recipient là chat_id/email), mỗi lần gửi
-- Telegram/Zalo/Email sinh một dòng. Nó không biểu diễn được "một thông báo,
-- nhiều người nhận, có trạng thái đã đọc riêng từng người" và không có chỗ cho
-- mức ưu tiên / deep link. Thêm cột vào đó sẽ làm hỏng enum alert_channel_type
-- và luồng đọc của họ, nên tách bảng riêng.
--
-- Chạy trên Supabase SQL Editor. Idempotent: chạy lại nhiều lần không lỗi,
-- kể cả trên cơ sở dữ liệu đã tạo bảng từ trước (dùng để nâng cấp thêm cột
-- deleted_at và nút xoá một thông báo).
-- ==============================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS public.push_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses (id) ON DELETE CASCADE,
    branch_id UUID REFERENCES public.branches (id) ON DELETE SET NULL,
    -- NULL = phát cho toàn bộ thành viên đang hoạt động của cơ sở.
    user_id UUID REFERENCES public.users (id) ON DELETE CASCADE,
    category TEXT NOT NULL DEFAULT 'COMPLAINT',
    priority TEXT NOT NULL DEFAULT 'NORMAL',
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    -- Đường dẫn nội bộ, ví dụ /complaints/<feedback_id> hoặc /reviews.
    deep_link TEXT,
    source_type TEXT,
    source_id UUID,
    read_at TIMESTAMPTZ,
    pushed_at TIMESTAMPTZ,
    push_error TEXT,
    -- Xoá mềm từ hộp thư: giữ dòng để unique index chống tạo lại cảnh báo.
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_push_notifications_priority CHECK (priority IN ('URGENT', 'NORMAL'))
);

COMMENT ON TABLE public.push_notifications IS
    'E35.2 (X6-01) — hộp thư thông báo đẩy của ứng dụng, có mức ưu tiên và deep link.';
-- Nâng cấp cho DB đã chạy bản cũ: CREATE TABLE IF NOT EXISTS ở trên không thêm
-- cột cho bảng có sẵn, nên phải ALTER riêng.
ALTER TABLE public.push_notifications
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
COMMENT ON COLUMN public.push_notifications.deleted_at IS
    'E35.2 — thời điểm người dùng xoá thông báo khỏi hộp thư. NULL = còn hiển thị.';
COMMENT ON COLUMN public.push_notifications.user_id IS
    'NULL = thông báo phát chung cho cơ sở; có giá trị = thông báo riêng của người dùng.';
COMMENT ON COLUMN public.push_notifications.priority IS
    'URGENT = ca khẩn (rung chuông riêng, xuyên chế độ im lặng), NORMAL = thường.';

-- Hộp thư của một người, mới nhất trước.
CREATE INDEX IF NOT EXISTS idx_push_notifications_user_created
    ON public.push_notifications (user_id, created_at DESC);

-- Phát chung theo cơ sở / chi nhánh.
CREATE INDEX IF NOT EXISTS idx_push_notifications_business_created
    ON public.push_notifications (business_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_push_notifications_branch_created
    ON public.push_notifications (branch_id, created_at DESC)
    WHERE branch_id IS NOT NULL;

-- Đếm số chưa đọc. DROP + CREATE (không dùng IF NOT EXISTS) để bản cũ được
-- cập nhật điều kiện deleted_at IS NULL, không bị giữ lại index cũ.
DROP INDEX IF EXISTS idx_push_notifications_unread;
CREATE INDEX idx_push_notifications_unread
    ON public.push_notifications (user_id, created_at DESC)
    WHERE read_at IS NULL AND deleted_at IS NULL;

-- Worker quét các dòng chưa đẩy.
DROP INDEX IF EXISTS idx_push_notifications_pending_push;
CREATE INDEX idx_push_notifications_pending_push
    ON public.push_notifications (created_at)
    WHERE pushed_at IS NULL AND deleted_at IS NULL;

-- Chống trùng khi đồng bộ từ nhật ký cảnh báo (N4): cùng nguồn + cùng người
-- nhận chỉ tạo một dòng. Dùng COALESCE vì unique thường không chặn được NULL.
CREATE UNIQUE INDEX IF NOT EXISTS uq_push_notifications_source
    ON public.push_notifications (
        source_type,
        source_id,
        COALESCE(user_id, '00000000-0000-0000-0000-000000000000'::UUID)
    )
    WHERE source_type IS NOT NULL AND source_id IS NOT NULL;

-- ==============================================================================
-- RLS: người dùng chỉ thấy thông báo của chính mình.
-- Ghi/đẩy do backend dùng service role, nên không tạo policy INSERT/UPDATE.
-- ==============================================================================
ALTER TABLE public.push_notifications ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS push_notifications_select_own ON public.push_notifications;
CREATE POLICY push_notifications_select_own ON public.push_notifications
    FOR SELECT TO authenticated
    USING (user_id = (SELECT auth.uid()));

COMMIT;

-- PostgREST phải nạp lại schema thì bảng mới có hiệu lực qua REST.
NOTIFY pgrst, 'reload schema';
