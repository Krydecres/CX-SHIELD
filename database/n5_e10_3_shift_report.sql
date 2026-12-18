-- SCRUM-289 (E10.3): báo cáo doanh thu & đánh giá theo ca / thu ngân (D5-09).
-- Bảng shifts và các cột pos_transactions.shift_id / cashier_membership_id đã có; chỉ thêm chỉ mục cho truy vấn báo cáo.

create index if not exists pos_transactions_integration_paid_at_idx
  on public.pos_transactions (integration_id, paid_at);

create index if not exists pos_transactions_shift_id_idx
  on public.pos_transactions (shift_id) where shift_id is not null;

create index if not exists survey_sessions_branch_started_at_idx
  on public.survey_sessions (branch_id, started_at);

create index if not exists shifts_branch_id_idx
  on public.shifts (branch_id);

-- Mã nhân viên dùng để khớp thu ngân trên hoá đơn POS.
create index if not exists memberships_business_staff_code_idx
  on public.memberships (business_id, lower(staff_code)) where staff_code is not null;
