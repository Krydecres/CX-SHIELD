-- ==============================================================================
-- SCRUM-167 — [E19.2] Giới hạn tần suất nhận voucher theo số điện thoại
--
-- Thêm cấu hình tần suất vào bảng rewards (mỗi cơ sở một cấu hình quà tri ân):
--   max_claims_per_phone — số lần tối đa một SĐT được cấp voucher trong cửa sổ
--   claim_window_days    — độ dài cửa sổ tính tần suất (ngày)
-- Mặc định: 1 lần / 30 ngày. Backend chặn claim vượt giới hạn bằng lỗi
-- REWARD_FREQUENCY_LIMIT_EXCEEDED. Idempotent.
-- ==============================================================================

BEGIN;

ALTER TABLE public.rewards
    ADD COLUMN IF NOT EXISTS max_claims_per_phone integer NOT NULL DEFAULT 1
        CHECK (max_claims_per_phone >= 1),
    ADD COLUMN IF NOT EXISTS claim_window_days integer NOT NULL DEFAULT 30
        CHECK (claim_window_days >= 1);

COMMIT;

NOTIFY pgrst, 'reload schema';
