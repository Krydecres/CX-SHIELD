-- ==============================================================================
-- EPIC 35 · E35.3 (M6-03 / SCRUM-493)
-- TRUNG TÂM THÔNG BÁO TRONG ỨNG DỤNG (IN-APP INBOX) & GIỜ YÊN TĨNH
--
-- 1. Mở rộng public.push_notifications thêm cột pinned_at để ghim việc cần làm.
-- 2. Bảo đảm bảng public.notification_preferences (giờ yên tĩnh theo từng loại)
--    tồn tại đầy đủ cột updated_at và RLS cho người dùng sở hữu.
-- Idempotent: có thể chạy lại nhiều lần không gây lỗi.
-- ==============================================================================

BEGIN;

ALTER TABLE public.push_notifications
    ADD COLUMN IF NOT EXISTS pinned_at TIMESTAMPTZ;

COMMENT ON COLUMN public.push_notifications.pinned_at IS
    'E35.3 (M6-03) — thời điểm người dùng ghim thông báo làm việc cần xử lý. NULL = chưa ghim.';

CREATE INDEX IF NOT EXISTS idx_push_notifications_user_pinned
    ON public.push_notifications (user_id, pinned_at DESC)
    WHERE pinned_at IS NOT NULL AND deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_push_notifications_user_category_created
    ON public.push_notifications (user_id, category, created_at DESC)
    WHERE deleted_at IS NULL;

CREATE TABLE IF NOT EXISTS public.notification_preferences (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users (id) ON DELETE CASCADE,
    category TEXT NOT NULL,
    push_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    quiet_from TIME,
    quiet_to TIME,
    min_priority INTEGER NOT NULL DEFAULT 1,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notification_preferences_user_category UNIQUE (user_id, category)
);

ALTER TABLE public.notification_preferences
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

CREATE INDEX IF NOT EXISTS idx_notification_preferences_user
    ON public.notification_preferences (user_id, category);

ALTER TABLE public.notification_preferences ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS notification_preferences_own ON public.notification_preferences;
CREATE POLICY notification_preferences_own
    ON public.notification_preferences
    FOR ALL TO authenticated
    USING (user_id = (SELECT auth.uid()))
    WITH CHECK (user_id = (SELECT auth.uid()));

COMMIT;

NOTIFY pgrst, 'reload schema';
