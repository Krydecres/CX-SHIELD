-- Lưu file người dùng tải lên (logo thương hiệu, ảnh đính kèm ticket) ngay trong Postgres.
-- Backend ghi/đọc bằng JDBC qua API /api/v1/files và /api/v1/public/files/{id},
-- thay cho Supabase Storage (vốn cần phiên Supabase Auth, không nhận JWT do backend tự ký).
create table if not exists public.stored_files (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  purpose text not null check (purpose in ('LOGO', 'TICKET_ATTACHMENT')),
  file_name text,
  content_type text not null,
  size_bytes integer not null check (size_bytes > 0 and size_bytes <= 5242880),
  data bytea not null,
  created_at timestamptz not null default now()
);

create index if not exists stored_files_owner_idx on public.stored_files (owner_id);

-- Không tạo policy: chỉ backend (service_role) đọc/ghi; người dùng tải file qua API của backend.
alter table public.stored_files enable row level security;
revoke all on public.stored_files from anon, authenticated;
