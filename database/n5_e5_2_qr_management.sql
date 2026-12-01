-- SCRUM-277 (E5.2): QR Code Management
-- Enforce: 1 ACTIVE QR per object per branch
-- Safe, idempotent migration. Does not drop/modify existing data or policies.

-- 1. Unique partial index for named targets (TABLE, AREA, DEPARTMENT)
-- Normalized with lower(btrim(name)) so case/whitespace variants cannot bypass uniqueness.
CREATE UNIQUE INDEX IF NOT EXISTS uq_qr_codes_active_named_target
    ON public.qr_codes (branch_id, type, lower(btrim(name)))
    WHERE status = 'ACTIVE'
      AND type IN ('TABLE', 'AREA', 'DEPARTMENT');

-- 2. Unique partial index for STAFF (identified by membership_id)
CREATE UNIQUE INDEX IF NOT EXISTS uq_qr_codes_active_staff
    ON public.qr_codes (branch_id, membership_id)
    WHERE status = 'ACTIVE'
      AND type = 'STAFF'
      AND membership_id IS NOT NULL;

-- 3. Unique partial index for SHIFT (identified by shift_id)
CREATE UNIQUE INDEX IF NOT EXISTS uq_qr_codes_active_shift
    ON public.qr_codes (branch_id, shift_id)
    WHERE status = 'ACTIVE'
      AND type = 'SHIFT'
      AND shift_id IS NOT NULL;

-- 4. Supporting indexes for lifecycle / lookup queries
CREATE INDEX IF NOT EXISTS idx_qr_codes_membership_id
    ON public.qr_codes (membership_id)
    WHERE membership_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_qr_codes_shift_id
    ON public.qr_codes (shift_id)
    WHERE shift_id IS NOT NULL;
