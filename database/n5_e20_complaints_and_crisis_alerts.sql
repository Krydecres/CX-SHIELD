-- SCRUM-261/263/265: expose feedback-backed complaints and their incident workflow to branch admins.
-- The canonical schema has no public.complaints table; customer complaints are feedbacks rated 1-3 stars.

alter table public.feedbacks enable row level security;
grant select on public.feedbacks to authenticated;

drop policy if exists feedbacks_select_branch_access on public.feedbacks;
create policy feedbacks_select_branch_access on public.feedbacks
  for select to authenticated
  using ((select private.has_branch_access(branch_id, NULL::text[])));

alter table public.incident_tickets enable row level security;
grant select, insert, update on public.incident_tickets to authenticated;

drop policy if exists incident_tickets_select_branch_access on public.incident_tickets;
create policy incident_tickets_select_branch_access on public.incident_tickets
  for select to authenticated
  using (exists (
    select 1 from public.feedbacks f
    where f.id = incident_tickets.feedback_id
      and (select private.has_branch_access(f.branch_id, NULL::text[]))
  ));

drop policy if exists incident_tickets_insert_managers on public.incident_tickets;
create policy incident_tickets_insert_managers on public.incident_tickets
  for insert to authenticated
  with check (exists (
    select 1 from public.feedbacks f
    where f.id = incident_tickets.feedback_id
      and (select private.has_branch_access(f.branch_id, array['OWNER', 'BRANCH_MANAGER']))
  ));

drop policy if exists incident_tickets_update_managers on public.incident_tickets;
create policy incident_tickets_update_managers on public.incident_tickets
  for update to authenticated
  using (exists (
    select 1 from public.feedbacks f
    where f.id = incident_tickets.feedback_id
      and (select private.has_branch_access(f.branch_id, array['OWNER', 'BRANCH_MANAGER']))
  ))
  with check (exists (
    select 1 from public.feedbacks f
    where f.id = incident_tickets.feedback_id
      and (select private.has_branch_access(f.branch_id, array['OWNER', 'BRANCH_MANAGER']))
  ));

alter table public.ticket_logs enable row level security;
grant select, insert on public.ticket_logs to authenticated;

drop policy if exists ticket_logs_select_branch_access on public.ticket_logs;
create policy ticket_logs_select_branch_access on public.ticket_logs
  for select to authenticated
  using (exists (
    select 1
    from public.incident_tickets t
    join public.feedbacks f on f.id = t.feedback_id
    where t.id = ticket_logs.ticket_id
      and (select private.has_branch_access(f.branch_id, NULL::text[]))
  ));

drop policy if exists ticket_logs_insert_branch_access on public.ticket_logs;
create policy ticket_logs_insert_branch_access on public.ticket_logs
  for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (
      select 1
      from public.incident_tickets t
      join public.feedbacks f on f.id = t.feedback_id
      where t.id = ticket_logs.ticket_id
        and (select private.has_branch_access(f.branch_id, array['OWNER', 'BRANCH_MANAGER']))
    )
  );

create index if not exists idx_incident_tickets_feedback_updated
  on public.incident_tickets (feedback_id, updated_at desc);
create index if not exists idx_ticket_logs_ticket_created
  on public.ticket_logs (ticket_id, created_at desc);
