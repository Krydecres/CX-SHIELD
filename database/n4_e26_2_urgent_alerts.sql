-- SCRUM-288 (E26.2): cảnh báo khẩn bằng SMS Flash / cuộc gọi tới quản lý khi khách yêu cầu gọi lại
-- hoặc chi nhánh vượt ngưỡng khủng hoảng (X4-03). Kết quả từng lần gửi lưu ở bảng notifications.

create table if not exists public.urgent_alert_settings (
  branch_id uuid primary key references public.branches (id) on delete cascade,
  is_enabled boolean not null default false,
  -- Số điện thoại nhận cảnh báo (quản lý ca, chủ quán), tối đa 5 số.
  phones text[] not null default '{}',
  sms_flash boolean not null default true,
  voice_call boolean not null default false,
  on_urgent_callback boolean not null default true,
  on_crisis boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.urgent_alert_settings enable row level security;
-- Backend đọc / ghi bằng service_role sau khi kiểm quyền; không cấp quyền trực tiếp cho client.
revoke all on public.urgent_alert_settings from anon, authenticated;

-- Danh sách cảnh báo khẩn theo chi nhánh trên X4-03.
create index if not exists notifications_feedback_type_idx
  on public.notifications (feedback_id, type) where feedback_id is not null;
create index if not exists feedbacks_branch_urgent_idx
  on public.feedbacks (branch_id, submitted_at desc) where is_urgent_callback = true;
