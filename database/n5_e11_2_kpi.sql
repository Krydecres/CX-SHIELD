-- SCRUM-290 (E11.2): KPI nhân viên / ca / khu vực & bảng đua top ca (D5-05).
-- Bảng kpi_settings đã có; mỗi chi nhánh một cấu hình cho mỗi phạm vi (SHIFT / STAFF / AREA).

create unique index if not exists kpi_settings_branch_scope_key
  on public.kpi_settings (branch_id, scope);

create index if not exists incident_tickets_feedback_updated_idx
  on public.incident_tickets (feedback_id, updated_at desc);
