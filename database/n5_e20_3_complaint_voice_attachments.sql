-- SCRUM-301 (E20.3): Quản lý tệp âm thanh trong hồ sơ khiếu nại CRM (bảng feedbacks).
-- Bảo đảm các cột lưu trữ tệp âm thanh tồn tại, bổ sung chỉ mục lọc khiếu nại có ghi âm
-- và chính sách RLS cho phép Chủ cơ sở / Quản lý chi nhánh đính kèm hoặc gỡ tệp ghi âm.

alter table public.feedbacks
  add column if not exists voice_record_url text,
  add column if not exists voice_duration_seconds integer,
  add column if not exists transcript_text text,
  add column if not exists stt_status text default 'NONE';

alter table public.feedbacks enable row level security;

grant update (voice_record_url, voice_duration_seconds, transcript_text, stt_status, updated_at)
  on public.feedbacks to authenticated;

drop policy if exists feedbacks_update_voice_managers on public.feedbacks;
create policy feedbacks_update_voice_managers on public.feedbacks
  for update to authenticated
  using ((select private.has_branch_access(branch_id, array['OWNER', 'BRANCH_MANAGER'])))
  with check ((select private.has_branch_access(branch_id, array['OWNER', 'BRANCH_MANAGER'])));

create index if not exists idx_feedbacks_branch_voice
  on public.feedbacks (branch_id, submitted_at desc)
  where voice_record_url is not null;
