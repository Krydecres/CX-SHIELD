-- ==============================================================================
-- E35.2 (X6-01) — DỮ LIỆU DEMO ĐỂ THỬ THÔNG BÁO ĐẨY
--
-- File này CHỈ để thử nghiệm trên môi trường phát triển. Nó tạo:
--   1 phiên khảo sát + 1 câu trả lời 2 sao + 1 góp ý
--   và 2 thông báo đẩy cho mọi thành viên đang hoạt động của cơ sở:
--     · KHẨN  — bấm vào mở đúng hồ sơ khiếu nại vừa tạo
--     · THƯỜNG — bấm vào mở hộp thư đánh giá
--
-- Chạy SAU khi đã chạy n6_e35_2_push_notifications.sql.
-- Chạy lại nhiều lần không tạo trùng (UUID cố định + ON CONFLICT).
--
-- Muốn dùng cơ sở khác: đổi v_biz ở dòng đầu của khối DO.
-- ==============================================================================

BEGIN;

DO $$
DECLARE
    v_biz      UUID := '84aff84d-575a-453a-990a-8a69694fc1db';
    v_branch   UUID;
    v_qr       UUID;
    v_session  UUID := 'e3520000-0000-4000-8000-000000000001';
    v_response UUID := 'e3520000-0000-4000-8000-000000000002';
    v_feedback UUID := 'e3520000-0000-4000-8000-000000000003';
    v_review   UUID := 'e3520000-0000-4000-8000-000000000004';
    v_member   RECORD;
BEGIN
    SELECT id INTO v_branch
    FROM public.branches
    WHERE business_id = v_biz
    ORDER BY created_at
    LIMIT 1;
    IF v_branch IS NULL THEN
        RAISE EXCEPTION 'Cơ sở % chưa có chi nhánh nào.', v_biz;
    END IF;

    SELECT id INTO v_qr
    FROM public.qr_codes
    WHERE branch_id = v_branch
    LIMIT 1;
    IF v_qr IS NULL THEN
        RAISE EXCEPTION 'Chi nhánh % chưa có mã QR nào.', v_branch;
    END IF;

    INSERT INTO public.survey_sessions
        (id, business_id, qr_code_id, branch_id, table_or_area_code, status, started_at, completed_at)
    VALUES
        (v_session, v_biz, v_qr, v_branch, 'Bàn 12', 'COMPLETED',
         NOW() - INTERVAL '6 minutes', NOW() - INTERVAL '5 minutes')
    ON CONFLICT (id) DO NOTHING;

    INSERT INTO public.survey_responses
        (id, business_id, session_id, star_rating, sentiment_group, rated_at)
    VALUES
        (v_response, v_biz, v_session, 2, 'UNSATISFIED', NOW() - INTERVAL '5 minutes')
    ON CONFLICT (id) DO NOTHING;

    INSERT INTO public.feedbacks
        (id, business_id, branch_id, response_id, comment_text, is_urgent_callback,
         urgency_level, status, submitted_at)
    VALUES
        (v_feedback, v_biz, v_branch, v_response,
         'Phục vụ chậm, đồ uống ra muộn 20 phút.', TRUE, 2, 'NEW',
         NOW() - INTERVAL '5 minutes')
    ON CONFLICT (id) DO NOTHING;

    FOR v_member IN
        SELECT user_id
        FROM public.memberships
        WHERE business_id = v_biz
          AND status = 'ACTIVE'
          AND deleted_at IS NULL
    LOOP
        -- Ca khẩn: mở đúng hồ sơ khiếu nại vừa tạo.
        INSERT INTO public.push_notifications
            (id, business_id, branch_id, user_id, category, priority, title, body,
             deep_link, source_type, source_id, created_at)
        VALUES
            (gen_random_uuid(), v_biz, v_branch, v_member.user_id, 'COMPLAINT', 'URGENT',
             'Khách chấm 2 sao — cần xử lý ngay',
             'Bàn 12: "Phục vụ chậm, đồ uống ra muộn 20 phút."',
             '/complaints/' || v_feedback, 'COMPLAINT', v_feedback, NOW())
        ON CONFLICT DO NOTHING;

        -- Ca thường: mở hộp thư đánh giá Google.
        INSERT INTO public.push_notifications
            (id, business_id, branch_id, user_id, category, priority, title, body,
             deep_link, source_type, source_id, created_at)
        VALUES
            (gen_random_uuid(), v_biz, v_branch, v_member.user_id, 'REVIEW', 'NORMAL',
             'Có đánh giá Google mới',
             'Nguyễn Thị A vừa để lại đánh giá 5 sao.',
             '/reviews', 'REVIEW', v_review, NOW() - INTERVAL '1 hour')
        ON CONFLICT DO NOTHING;
    END LOOP;
END $$;

COMMIT;

-- Xem lại kết quả:
-- SELECT priority, title, deep_link, user_id, read_at
-- FROM public.push_notifications ORDER BY created_at DESC LIMIT 10;

-- Dọn dữ liệu demo khi không cần nữa:
-- DELETE FROM public.push_notifications
--  WHERE source_id IN ('e3520000-0000-4000-8000-000000000003',
--                      'e3520000-0000-4000-8000-000000000004');
-- DELETE FROM public.feedbacks        WHERE id = 'e3520000-0000-4000-8000-000000000003';
-- DELETE FROM public.survey_responses WHERE id = 'e3520000-0000-4000-8000-000000000002';
-- DELETE FROM public.survey_sessions  WHERE id = 'e3520000-0000-4000-8000-000000000001';
