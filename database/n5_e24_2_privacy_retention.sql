-- SCRUM-308 / E24.2: privacy preferences, retention rules and data subject requests.
-- Safe defaults: retention is opt-in; applying this migration never processes existing customer data.
do $$ begin create type public.retention_action as enum ('ANONYMIZE','DELETE'); exception when duplicate_object then null; end $$;
do $$ begin create type public.dsr_type as enum ('ACCESS','RECTIFY','ERASE','RESTRICT','EXPORT'); exception when duplicate_object then null; end $$;
do $$ begin create type public.dsr_status as enum ('RECEIVED','IN_PROGRESS','COMPLETED','REJECTED'); exception when duplicate_object then null; end $$;
create table if not exists public.security_privacy_settings (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null unique references public.businesses(id) on delete cascade,
  auto_retention_enabled boolean not null default false,
  alert_on_delete boolean not null default true,
  alert_on_reply_edit boolean not null default true,
  alert_voucher_spike boolean not null default true,
  alert_new_device boolean not null default true,
  alert_recipients text[] not null default '{}',
  show_consent boolean not null default true,
  require_consent boolean not null default false,
  policy_url text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
alter table public.security_privacy_settings add column if not exists auto_retention_enabled boolean not null default false;
alter table public.security_privacy_settings alter column auto_retention_enabled set default false;

create table if not exists public.retention_policies (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  data_type text not null check (data_type in ('CUSTOMER_PROFILE','FEEDBACK','SURVEY_SESSION','SURVEY_RESPONSE','SURVEY_ANSWER','NPS_RESPONSE','POS_TRANSACTION')),
  action public.retention_action not null,
  after_days integer not null check (after_days between 30 and 3650),
  enabled boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (business_id, data_type)
);
alter table public.retention_policies alter column enabled set default false;

create table if not exists public.data_subject_requests (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  code text not null unique,
  customer_id uuid not null references public.customers(id) on delete restrict,
  type public.dsr_type not null,
  channel text not null default 'STAFF',
  received_at timestamptz not null default now(),
  due_at timestamptz not null default (now() + interval '30 days'),
  status public.dsr_status not null default 'RECEIVED',
  result_file_url text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.retention_job_runs (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  ran_at timestamptz not null default now(),
  anonymized_count integer not null default 0,
  deleted_count integer not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.security_privacy_settings enable row level security;
alter table public.retention_policies enable row level security;
alter table public.data_subject_requests enable row level security;
alter table public.retention_job_runs enable row level security;

drop policy if exists privacy_settings_member_read on public.security_privacy_settings;
create policy privacy_settings_member_read on public.security_privacy_settings for select to authenticated
using (exists (select 1 from public.memberships m where m.business_id = security_privacy_settings.business_id and m.user_id = auth.uid() and m.status = 'ACTIVE' and m.deleted_at is null));
drop policy if exists privacy_settings_owner_write on public.security_privacy_settings;
create policy privacy_settings_owner_write on public.security_privacy_settings for all to authenticated
using (exists (select 1 from public.memberships m join public.roles r on r.id=m.role_id where m.business_id=security_privacy_settings.business_id and m.user_id=auth.uid() and m.status='ACTIVE' and m.deleted_at is null and r.name='OWNER'))
with check (exists (select 1 from public.memberships m join public.roles r on r.id=m.role_id where m.business_id=security_privacy_settings.business_id and m.user_id=auth.uid() and m.status='ACTIVE' and m.deleted_at is null and r.name='OWNER'));

drop policy if exists retention_policies_owner_only on public.retention_policies;
create policy retention_policies_owner_only on public.retention_policies for all to authenticated
using (exists (select 1 from public.memberships m join public.roles r on r.id=m.role_id where m.business_id=retention_policies.business_id and m.user_id=auth.uid() and m.status='ACTIVE' and m.deleted_at is null and r.name='OWNER'))
with check (exists (select 1 from public.memberships m join public.roles r on r.id=m.role_id where m.business_id=retention_policies.business_id and m.user_id=auth.uid() and m.status='ACTIVE' and m.deleted_at is null and r.name='OWNER'));

drop policy if exists dsr_owner_only on public.data_subject_requests;
create policy dsr_owner_only on public.data_subject_requests for all to authenticated
using (exists (select 1 from public.memberships m join public.roles r on r.id=m.role_id where m.business_id=data_subject_requests.business_id and m.user_id=auth.uid() and m.status='ACTIVE' and m.deleted_at is null and r.name='OWNER'))
with check (exists (select 1 from public.memberships m join public.roles r on r.id=m.role_id where m.business_id=data_subject_requests.business_id and m.user_id=auth.uid() and m.status='ACTIVE' and m.deleted_at is null and r.name='OWNER'));

drop policy if exists retention_job_runs_owner_read on public.retention_job_runs;
create policy retention_job_runs_owner_read on public.retention_job_runs for select to authenticated
using (exists (select 1 from public.memberships m join public.roles r on r.id=m.role_id where m.business_id=retention_job_runs.business_id and m.user_id=auth.uid() and m.status='ACTIVE' and m.deleted_at is null and r.name='OWNER'));

create or replace function public.execute_privacy_retention(p_business_id uuid)
returns table(anonymized_count integer, deleted_count integer)
language plpgsql security definer set search_path = public, pg_temp as $$
declare p record; n integer; total_anonymized integer := 0; total_deleted integer := 0; cutoff timestamptz;
begin
  if not coalesce((select auto_retention_enabled from public.security_privacy_settings where business_id=p_business_id),false) then
    return query select 0,0; return;
  end if;
  for p in select data_type,action,after_days from public.retention_policies where business_id=p_business_id and enabled order by data_type loop
    cutoff := now() - make_interval(days => p.after_days);
    n := 0;
    if p.data_type = 'CUSTOMER_PROFILE' then
      update public.customers set name='Khách hàng ẩn danh', full_name='Khách hàng ẩn danh', phone=null, phone_number=null,
        email=null, zalo_id=null, birthday=null, consent_at=null, anonymized_at=now(), updated_at=now()
      where business_id=p_business_id and created_at < cutoff and anonymized_at is null;
      get diagnostics n = row_count;
      update public.feedbacks set customer_phone=null, customer_id=null, comment_text=null, content_text=null,
        transcript_text=null, audio_transcript=null, voice_record_url=null, audio_url=null, consent_at=null, updated_at=now()
      where business_id=p_business_id and customer_id in (select id from public.customers where business_id=p_business_id and created_at < cutoff);
      update public.survey_sessions set customer_id=null, client_ip=null, user_agent=null, updated_at=now()
      where business_id=p_business_id and customer_id in (select id from public.customers where business_id=p_business_id and created_at < cutoff);
    elsif p.data_type = 'FEEDBACK' then
      update public.feedbacks set customer_phone=null, customer_id=null, comment_text=null, content_text=null,
        transcript_text=null, audio_transcript=null, voice_record_url=null, audio_url=null, consent_at=null, updated_at=now()
      where business_id=p_business_id and created_at < cutoff;
      get diagnostics n = row_count;
    elsif p.data_type = 'SURVEY_SESSION' then
      update public.survey_sessions set customer_id=null,client_ip=null,user_agent=null,updated_at=now()
      where business_id=p_business_id and started_at < cutoff;
      get diagnostics n = row_count;
    elsif p.data_type = 'SURVEY_RESPONSE' then
      update public.survey_responses set copied_prompt_text=null
      where business_id=p_business_id and rated_at < cutoff and copied_prompt_text is not null;
      get diagnostics n = row_count;
      update public.survey_sessions s set customer_id=null,client_ip=null,user_agent=null,updated_at=now()
      where s.business_id=p_business_id and exists
        (select 1 from public.survey_responses sr where sr.session_id=s.id and sr.business_id=p_business_id and sr.rated_at < cutoff);
    elsif p.data_type = 'SURVEY_ANSWER' then
      update public.survey_answers set respondent_name=null,respondent_phone=null,answers_json='[]'::jsonb
      where business_id=p_business_id and submitted_at < cutoff;
      get diagnostics n = row_count;
    elsif p.data_type = 'NPS_RESPONSE' then
      update public.nps_responses set customer_name=null,customer_phone=null,comment_text=null
      where business_id=p_business_id and submitted_at < cutoff;
      get diagnostics n = row_count;
    elsif p.data_type = 'POS_TRANSACTION' then
      update public.pos_transactions pt set customer_name=null,customer_phone=null,raw_payload=null,updated_at=now()
      from public.pos_integrations pi join public.branches b on b.id=pi.branch_id
      where pt.integration_id=pi.id and b.business_id=p_business_id and pt.paid_at < cutoff;
      get diagnostics n = row_count;
    else
      raise exception 'Unsupported privacy data type: %', p.data_type;
    end if;
    if p.action = 'DELETE' then total_deleted := total_deleted + n; else total_anonymized := total_anonymized + n; end if;
  end loop;
  insert into public.retention_job_runs(business_id,ran_at,anonymized_count,deleted_count)
    values(p_business_id,now(),total_anonymized,total_deleted);
  return query select total_anonymized,total_deleted;
end; $$;

revoke all on function public.execute_privacy_retention(uuid) from public, anon, authenticated;
grant execute on function public.execute_privacy_retention(uuid) to service_role;

create or replace function public.update_data_subject_request(
  p_business_id uuid,p_request_id uuid,p_status public.dsr_status,p_result_file_url text default null)
returns setof public.data_subject_requests
language plpgsql security definer set search_path = public, pg_temp as $$
declare req public.data_subject_requests%rowtype; customer_phone_value text; changed integer := 0;
begin
  select * into req from public.data_subject_requests where business_id=p_business_id and id=p_request_id for update;
  if not found then return; end if;
  if req.type='ERASE' and p_status='COMPLETED' then
    select coalesce(phone_number,phone) into customer_phone_value from public.customers where business_id=p_business_id and id=req.customer_id;
    update public.feedbacks set customer_phone=null,customer_id=null,comment_text=null,content_text=null,
      transcript_text=null,audio_transcript=null,voice_record_url=null,audio_url=null,consent_at=null,updated_at=now()
      where business_id=p_business_id and (customer_id=req.customer_id or (customer_phone_value is not null and customer_phone=customer_phone_value));
    get diagnostics changed = row_count;
    update public.survey_sessions set customer_id=null,client_ip=null,user_agent=null,updated_at=now()
      where business_id=p_business_id and customer_id=req.customer_id;
    update public.survey_answers set respondent_name=null,respondent_phone=null,answers_json='[]'::jsonb
      where business_id=p_business_id and respondent_phone=customer_phone_value;
    update public.nps_responses set customer_name=null,customer_phone=null,comment_text=null
      where business_id=p_business_id and customer_phone=customer_phone_value;
    update public.pos_transactions pt set customer_name=null,customer_phone=null,raw_payload=null,updated_at=now()
      from public.pos_integrations pi join public.branches b on b.id=pi.branch_id
      where pt.integration_id=pi.id and b.business_id=p_business_id and pt.customer_phone=customer_phone_value;
    update public.customers set name='Khách hàng ẩn danh',full_name='Khách hàng ẩn danh',phone=null,phone_number=null,
      email=null,zalo_id=null,birthday=null,consent_at=null,anonymized_at=now(),updated_at=now()
      where business_id=p_business_id and id=req.customer_id;
    insert into public.retention_job_runs(business_id,ran_at,anonymized_count,deleted_count)
      values(p_business_id,now(),1+changed,0);
  end if;
  update public.data_subject_requests set status=p_status,result_file_url=p_result_file_url,updated_at=now()
    where id=p_request_id and business_id=p_business_id returning * into req;
  return next req;
end; $$;

revoke all on function public.update_data_subject_request(uuid,uuid,public.dsr_status,text) from public, anon, authenticated;
grant execute on function public.update_data_subject_request(uuid,uuid,public.dsr_status,text) to service_role;

