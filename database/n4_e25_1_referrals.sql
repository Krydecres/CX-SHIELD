-- Migration: n4_e25_1_referrals
-- Jira: SCRUM-281 – [E25.1] Link giới thiệu sau khảo sát (M2-03)
-- Description:
--   Tạo bảng public.referrals lưu trữ mã giới thiệu duy nhất gắn với mỗi survey_session đã hoàn thành.
--   Không lưu URL chứa domain cố định; chỉ lưu referral_code ngẫu nhiên.

CREATE TABLE IF NOT EXISTS public.referrals (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    survey_session_id uuid NOT NULL UNIQUE REFERENCES public.survey_sessions(id) ON DELETE CASCADE,
    business_id uuid NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    branch_id uuid REFERENCES public.branches(id) ON DELETE SET NULL,
    referral_code varchar(32) NOT NULL UNIQUE,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_referrals_business_id
    ON public.referrals (business_id);

CREATE INDEX IF NOT EXISTS idx_referrals_referral_code
    ON public.referrals (referral_code);
