-- ==============================================================================
-- SCRUM-166 — [E19.1] Cấu hình giới hạn rate limit / IP blocking
--
-- Hai bảng mới phục vụ bộ lọc RateLimitIpBlockFilter của backend:
--   security_rate_limit_configs — hạn mức số request/phút theo IP cho các
--       endpoint công khai (/api/v1/public/**, /api/v1/feedbacks/**).
--       business_id NULL = áp dụng toàn cục; có business_id = riêng cơ sở đó.
--   blocked_ips — danh sách IP bị chặn (toàn cục hoặc theo cơ sở);
--       blocked_until NULL = chặn vĩnh viễn.
-- Backend truy cập qua service_role và tự kiểm tra quyền OWNER/ADMIN ở tầng
-- service, nên bật RLS mà không tạo policy mở cho anon/authenticated.
-- Idempotent.
-- ==============================================================================

BEGIN;

CREATE TABLE IF NOT EXISTS public.security_rate_limit_configs (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id uuid REFERENCES public.businesses(id),
    path_pattern text NOT NULL,
    requests_per_minute integer NOT NULL DEFAULT 60 CHECK (requests_per_minute >= 1),
    is_enabled boolean NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_rate_limit_business_pattern UNIQUE (business_id, path_pattern)
);

CREATE TABLE IF NOT EXISTS public.blocked_ips (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id uuid REFERENCES public.businesses(id),
    ip_address text NOT NULL,
    reason text,
    blocked_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_blocked_ips_ip_active
    ON public.blocked_ips (ip_address, blocked_until);

CREATE INDEX IF NOT EXISTS idx_blocked_ips_business
    ON public.blocked_ips (business_id, created_at DESC);

ALTER TABLE public.security_rate_limit_configs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blocked_ips ENABLE ROW LEVEL SECURITY;

-- Cấu hình toàn cục mặc định cho hai nhóm endpoint công khai.
INSERT INTO public.security_rate_limit_configs (business_id, path_pattern, requests_per_minute, is_enabled)
VALUES
    (NULL, '/api/v1/public/**', 60, TRUE),
    (NULL, '/api/v1/feedbacks/**', 60, TRUE)
ON CONFLICT (business_id, path_pattern) DO NOTHING;

COMMIT;

NOTIFY pgrst, 'reload schema';
