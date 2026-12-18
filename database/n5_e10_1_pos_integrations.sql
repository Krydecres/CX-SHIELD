-- E10.1 (SCRUM-149 / SCRUM-284): Kết nối POS qua API / Webhook.
-- Bảng pos_integrations, pos_transactions đã có trên CSDL; file này tạo lại nếu chưa có
-- và bổ sung các cột phục vụ kết nối KiotViet thật + webhook có mã xác thực.

create table if not exists public.pos_integrations (
  id uuid primary key default gen_random_uuid(),
  branch_id uuid not null references public.branches (id) on delete cascade,
  provider text not null,                          -- KIOTVIET | SAPO | CUKCUK | IPOS | OTHER
  connection_name text,
  client_id text,
  client_secret text,                              -- mã hoá AES-GCM (cxshield.webhook.encryption-key)
  webhook_url text,
  field_mapping jsonb not null default '{}'::jsonb,
  print_qr_on_bill boolean not null default false,
  cta_text text,
  zns_enabled boolean not null default false,
  zns_template text,
  zns_delay_minutes integer check (zns_delay_minutes is null or zns_delay_minutes >= 0),
  status text,                                     -- PENDING | CONNECTED | ERROR | DISABLED
  last_connected_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.pos_transactions (
  id uuid primary key default gen_random_uuid(),
  integration_id uuid not null references public.pos_integrations (id),
  invoice_code text not null,
  table_code text,
  paid_at timestamptz not null,
  cashier_membership_id uuid references public.memberships (id) on delete set null,
  shift_id uuid references public.shifts (id) on delete set null,
  amount bigint not null check (amount >= 0),
  customer_phone text,
  survey_channel text,
  survey_status text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint uq_pos_transactions_invoice unique (integration_id, invoice_code)
);

alter table public.pos_integrations
  add column if not exists external_account text,     -- KiotViet: tên gian hàng (header Retailer)
  add column if not exists external_branch_id text,   -- id chi nhánh bên POS để lọc hoá đơn
  add column if not exists inbound_token_hash text,   -- SHA-256 mã webhook POS gọi vào
  add column if not exists inbound_token_prefix text, -- vài ký tự đầu để hiển thị
  add column if not exists webhook_secret text,       -- secret (mã hoá AES) đăng ký với KiotViet
  add column if not exists external_webhook_id text,  -- id webhook đã đăng ký bên KiotViet
  add column if not exists last_synced_at timestamptz,
  add column if not exists last_error text;
create unique index if not exists uq_pos_integrations_inbound_token
  on public.pos_integrations (inbound_token_hash)
  where inbound_token_hash is not null;

alter table public.pos_transactions
  add column if not exists external_id text,
  add column if not exists source text not null default 'WEBHOOK', -- WEBHOOK | SYNC | TEST
  add column if not exists customer_name text,
  add column if not exists raw_payload jsonb;
