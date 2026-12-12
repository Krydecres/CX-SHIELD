# Test Report — SCRUM-321: [E20.1] Kiểm thử chức năng nút ghi âm góp ý

- **Story cha:** SCRUM-169 (`[E20.1] Nút ghi âm góp ý`)
- **Task code liên quan:** SCRUM-262 (Dev: Long Quốc Cường)
- **Loại kiểm thử:** Black-box thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Môi trường:** `origin/dev@b913764`, Backend `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật.
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 12/12/2026

## 1. Tổng hợp kết quả
- **Tổng số test case:** 4
- **Pass:** 2 (`TC-BB-321-01`, `TC-BB-321-03`)
- **Fail:** 2 (`TC-BB-321-02`, `TC-BB-321-04`)
- **Blocked:** 0
- **Bug phát hiện:**
  - [SCRUM-601](https://nhom3qnu.atlassian.net/browse/SCRUM-601) (`High` — mới tạo, gán Long Quốc Cường): Màn M1-04 thiếu chức năng ghi âm tệp audio và nghe lại; nút Micro chỉ gọi Web Speech STT và không phản hồi trên Chrome Web (`voice_record_url=NULL`).
  - [SCRUM-598](https://nhom3qnu.atlassian.net/browse/SCRUM-598) (`Highest` — liên kết, gán Dang Ngoc Chau): `POST /api/v1/feedbacks` trả `500 INTERNAL_ERROR` do reCAPTCHA mặc định bật nhưng chưa cấu hình key/token.

## 2. Danh sách ảnh bằng chứng (`testing/SCRUM-321/evidence/`)
- `tc01_m1_04_mic_visible.png`, `tc02_mic_clicked.png`, `tc03_empty_validation.png`, `db_supabase_feedbacks_321.png`
