-- SCRUM-285 (E10.2): QR động trên bill và gửi Zalo ZNS khảo sát sau thanh toán (D5-08).
-- Mỗi kết nối POS có một cấu hình khảo sát; QR trên bill trỏ tới {FRONTEND_URL}/s/{bill_prefix}.{mã hoá đơn}.

create table if not exists public.pos_survey_settings (
  integration_id uuid primary key references public.pos_integrations (id) on delete cascade,
  -- NONE: tắt; BILL_QR: chỉ in QR trên bill; ZNS: chỉ gửi tin sau thanh toán; BOTH: cả hai.
  survey_mode text not null default 'BILL_QR' check (survey_mode in ('NONE', 'BILL_QR', 'ZNS', 'BOTH')),
  delay_minutes integer not null default 0 check (delay_minutes between 0 and 1440),
  sms_fallback boolean not null default true,
  message_template text,
  bill_prefix text not null unique,
  bill_qr_code_id uuid references public.qr_codes (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.pos_survey_settings enable row level security;
-- Backend đọc / ghi bằng service_role sau khi kiểm quyền OWNER / BRANCH_MANAGER; không cấp quyền trực tiếp cho client.
revoke all on public.pos_survey_settings from anon, authenticated;

-- Liên kết tin khảo sát với hoá đơn để hiện trạng thái trên D5-08.
alter table public.outbound_messages add column if not exists pos_transaction_id uuid
  references public.pos_transactions (id) on delete set null;
create index if not exists outbound_messages_pos_transaction_idx
  on public.outbound_messages (pos_transaction_id) where pos_transaction_id is not null;

create index if not exists customers_business_phone_idx on public.customers (business_id, phone);
