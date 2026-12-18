-- ==============================================================================
-- EPIC 31 · E31.2 (D5-06 / SCRUM-293) — BÁO CÁO TỶ LỆ KHÁCH HÀNG TỪNG CHÊ QUAY LẠI
-- Tạo view public.v_returning_detractors đối chiếu khách từng góp ý 1–3 sao
-- có lượt đánh giá hoặc đổi voucher quay lại sau thời điểm chê.
-- Idempotent: chạy lại nhiều lần không lỗi.
-- ==============================================================================

BEGIN;

CREATE OR REPLACE VIEW public.v_returning_detractors AS
WITH negative_events AS (
    SELECT
        f.business_id,
        f.branch_id,
        COALESCE(f.customer_id::text, NULLIF(REGEXP_REPLACE(COALESCE(f.customer_phone, ''), '[\s.-]', '', 'g'), '')) AS customer_key,
        f.customer_id,
        COALESCE(NULLIF(TRIM(c.full_name), ''), f.customer_phone, 'Khách hàng') AS customer_name,
        f.customer_phone,
        MIN(COALESCE(f.submitted_at, f.created_at)) AS first_negative_at,
        MIN(COALESCE(sr.star_rating, f.rating, 1)) AS initial_star_rating
    FROM public.feedbacks f
    LEFT JOIN public.survey_responses sr ON sr.id = f.response_id
    LEFT JOIN public.customers c ON c.id = f.customer_id
    WHERE COALESCE(sr.star_rating, f.rating, 1) <= 3
      AND (f.customer_id IS NOT NULL OR NULLIF(TRIM(COALESCE(f.customer_phone, '')), '') IS NOT NULL)
    GROUP BY
        f.business_id,
        f.branch_id,
        COALESCE(f.customer_id::text, NULLIF(REGEXP_REPLACE(COALESCE(f.customer_phone, ''), '[\s.-]', '', 'g'), '')),
        f.customer_id,
        COALESCE(NULLIF(TRIM(c.full_name), ''), f.customer_phone, 'Khách hàng'),
        f.customer_phone
),
subsequent_visits AS (
    SELECT
        ne.business_id,
        ne.branch_id,
        ne.customer_key,
        COUNT(DISTINCT sr2.id) AS return_visit_count,
        MAX(sr2.rated_at) AS last_return_at,
        MAX(sr2.star_rating) AS latest_star_rating
    FROM negative_events ne
    JOIN public.survey_sessions ss2 ON ss2.business_id = ne.business_id
    JOIN public.survey_responses sr2 ON sr2.session_id = ss2.id
    LEFT JOIN public.feedbacks f2 ON f2.response_id = sr2.id
    WHERE sr2.rated_at > ne.first_negative_at
      AND (
          (ne.customer_id IS NOT NULL AND ss2.customer_id = ne.customer_id)
          OR (ne.customer_phone IS NOT NULL AND f2.customer_phone = ne.customer_phone)
      )
    GROUP BY ne.business_id, ne.branch_id, ne.customer_key
)
SELECT
    ne.business_id,
    ne.branch_id,
    br.name AS branch_name,
    ne.customer_key,
    ne.customer_name,
    ne.customer_phone,
    ne.initial_star_rating,
    ne.first_negative_at,
    COALESCE(sv.return_visit_count, 0) AS return_visit_count,
    (COALESCE(sv.return_visit_count, 0) > 0) AS returned,
    sv.last_return_at,
    sv.latest_star_rating,
    (COALESCE(sv.latest_star_rating, 0) >= 4) AS improved_to_satisfied
FROM negative_events ne
LEFT JOIN subsequent_visits sv
    ON sv.business_id = ne.business_id
   AND sv.branch_id = ne.branch_id
   AND sv.customer_key = ne.customer_key
LEFT JOIN public.branches br ON br.id = ne.branch_id;

GRANT SELECT ON public.v_returning_detractors TO authenticated;

COMMIT;

NOTIFY pgrst, 'reload schema';
