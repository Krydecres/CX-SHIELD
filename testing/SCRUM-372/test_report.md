# Test Report — SCRUM-372: [E19.3] Kiểm thử chức năng tích hợp reCAPTCHA v3

- **Story cha:** SCRUM-168 (`[E19.3] Tích hợp reCAPTCHA v3`)
- **Task code liên quan:** SCRUM-279 (Dev: Dang Ngoc Chau)
- **Loại kiểm thử:** Black-box thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Môi trường:** `origin/dev@b913764`, Backend `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật.
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 12/12/2026

## 1. Tổng hợp kết quả
- **Tổng số test case:** 3
- **Pass:** 1 (`TC-BB-372-03`)
- **Fail:** 2 (`TC-BB-372-01`, `TC-BB-372-02`)
- **Blocked:** 0
- **Bug phát hiện:**
  - [SCRUM-598](https://nhom3qnu.atlassian.net/browse/SCRUM-598) (`Highest` — mới tạo, gán Dang Ngoc Chau): Gửi góp ý thật trên M1-04 (cả cửa sổ thường lẫn cửa sổ ẩn danh) đều trả `HTTP 500 INTERNAL_ERROR` do `cxshield.recaptcha.enabled=true` mặc định nhưng chưa có `RECAPTCHA_SECRET_KEY`/`RECAPTCHA_ALLOWED_HOSTNAMES` trên môi trường nhóm và bảng `public.feedbacks` chưa có cột lưu điểm `recaptcha_score`.

## 2. Danh sách ảnh bằng chứng (`testing/SCRUM-372/evidence/`)
- `tc01_normal_before_submit.png`, `tc01_normal_submitted.png`, `tc02_incognito_submitted.png`, `db_supabase_feedbacks_372.png`
