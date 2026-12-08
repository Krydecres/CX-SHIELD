-- ==============================================================================
-- E33.2 / D6-05 — hướng dẫn tương tác đúng nút cần bấm cho checklist
-- Chạy được nhiều lần (idempotent).
-- ==============================================================================

ALTER TABLE IF EXISTS public.onboarding_checklist_items
    ADD COLUMN IF NOT EXISTS target_path TEXT,
    ADD COLUMN IF NOT EXISTS target_label TEXT;

-- Phòng trường hợp database vẫn dùng tên bảng cũ.
ALTER TABLE IF EXISTS public.onboarding_checklists
    ADD COLUMN IF NOT EXISTS target_path TEXT,
    ADD COLUMN IF NOT EXISTS target_label TEXT;
