-- SCRUM-291 (E11.3): bản tin AI hằng tuần / tháng gửi qua email, Telegram, Zalo (D5-04).
-- Bảng ai_report_settings (unique business_id) và ai_reports đã có; thêm cờ bật / tắt và kỳ đã gửi gần nhất
-- để bộ hẹn giờ không gửi trùng.

alter table public.ai_report_settings add column if not exists is_enabled boolean not null default false;
alter table public.ai_report_settings add column if not exists last_sent_period text;
alter table public.ai_report_settings add column if not exists last_error text;

create index if not exists ai_reports_business_period_idx on public.ai_reports (business_id, type, period);
