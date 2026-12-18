-- SCRUM-302 (E21.2): Phân luồng tỷ lệ % đánh giá đa nền tảng trên review_platforms.
-- Bảo đảm cột routing_weight_percent có ràng buộc [0, 100] và chỉ mục thống kê phân bổ thực tế.

alter table public.review_platforms
  add column if not exists routing_weight_percent numeric(5, 2) not null default 100.00;

do $$
begin
  if not exists (
    select 1
    from pg_constraint
    where conname = 'chk_review_platforms_routing_weight_range'
      and conrelid = 'public.review_platforms'::regclass
  ) then
    alter table public.review_platforms
      add constraint chk_review_platforms_routing_weight_range
      check (routing_weight_percent >= 0 and routing_weight_percent <= 100);
  end if;
end $$;

create index if not exists idx_review_platforms_branch_active
  on public.review_platforms (branch_id, is_active);

create index if not exists idx_survey_responses_platform_redirect
  on public.survey_responses (review_platform_id, redirect_clicked_at)
  where review_platform_id is not null;
