-- Migration: n6_audit_hardening_checks
-- Audit toàn diện 10 stories (SCRUM-139/138/137/128/164/165/166/167/169/183):
-- thêm CHECK chặn dữ liệu cấu hình vô hiệu lọt vào DB qua đường ghi trực tiếp.
--  * alert_rules.threshold_count: 0/âm khiến điều kiện "lặp sao 1" luôn đúng -> cảnh báo khủng hoảng giả.
--  * alert_rules.time_window_minutes: cửa sổ thời gian phải >= 1 phút.
--  * businesses.thank_you_delay_minutes: độ trễ gửi tin cảm ơn không được âm.

BEGIN;

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'alert_rules_threshold_count_positive'
  ) THEN
    ALTER TABLE public.alert_rules
      ADD CONSTRAINT alert_rules_threshold_count_positive
      CHECK (threshold_count IS NULL OR threshold_count >= 1);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'alert_rules_time_window_positive'
  ) THEN
    ALTER TABLE public.alert_rules
      ADD CONSTRAINT alert_rules_time_window_positive
      CHECK (time_window_minutes IS NULL OR time_window_minutes >= 1);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'businesses_thank_you_delay_nonnegative'
  ) THEN
    ALTER TABLE public.businesses
      ADD CONSTRAINT businesses_thank_you_delay_nonnegative
      CHECK (thank_you_delay_minutes >= 0);
  END IF;
END $$;

COMMIT;

NOTIFY pgrst, 'reload schema';
