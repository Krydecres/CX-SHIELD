# Test Report — SCRUM-312: [E6.2] Kiểm thử chức năng màn nhận và lưu voucher

- **Story cha:** SCRUM-138 (`[E6.2] Màn hình Nhận & Lưu Voucher`)
- **Task code liên quan:** SCRUM-258 (Dev: Long Quốc Cường)
- **Loại kiểm thử:** Black-box thủ công trên ứng dụng chạy thật (`qa-bb`)
- **Môi trường:** `origin/dev@b913764`, Backend `http://localhost:8080` + Flutter Web `http://localhost:3000` + Supabase Postgres thật (`rpfuwnwanlbovozkykee`).
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 12/12/2026

## 1. Tổng hợp kết quả
- **Tổng số test case:** 5
- **Pass:** 3 (`TC-BB-312-01`, `TC-BB-312-02`, `TC-BB-312-03`)
- **Fail:** 2 (`TC-BB-312-04`, `TC-BB-312-05`)
- **Blocked:** 0
- **Bug phát hiện / xác nhận thực tế:**
  - [SCRUM-600](https://nhom3qnu.atlassian.net/browse/SCRUM-600) (`High` — mới tạo, gán Long Quốc Cường): Quét QR không tồn tại (`/s/INVALID-QR-999`) bị 400 nhưng UI tự fallback hiện cơ sở giả `Maison Coffee & Bistro`.
  - [SCRUM-549](https://nhom3qnu.atlassian.net/browse/SCRUM-549) (`High` — xác nhận tái hiện trên app thật): M2-02 thiếu nút lưu ảnh voucher và mất trắng voucher khi reload trang.
  - *(Liên quan luồng gửi góp ý 2 sao: [SCRUM-598](https://nhom3qnu.atlassian.net/browse/SCRUM-598) `Highest` — `POST /api/v1/feedbacks` trả 500 do reCAPTCHA).*

## 2. Đối chiếu CSDL Supabase Postgres thật
- Bảng `public.vouchers` ghi nhận đúng 2 voucher mới phát hành trong phiên test:
  - `VBUP6TLJRU` (`ACTIVE`, `2026-12-12 11:16:16`) — từ khảo sát 5 sao (`MC-BAN857`).
  - `TRZXKZUPKJ` (`ACTIVE`, `2026-12-12 11:17:02`) — từ khảo sát 2 sao (`MC-BAN857`).
- Ảnh bằng chứng DB: `testing/SCRUM-312/evidence/db_supabase_vouchers_312.png`.

## 3. Danh sách ảnh bằng chứng (`testing/SCRUM-312/evidence/`)
- `tc01_m1_01_scan_qr.png`, `tc01_m1_02_5star_reward.png`, `tc01_m2_02_voucher_5star.png`, `tc01_m2_02_copied.png`
- `tc02_m1_04_2star_form.png`, `tc02_m1_06_2star_thankyou_voucher.png`, `tc02_m2_02_voucher_2star.png`
- `tc03_m1_02_no_reward_mcb04.png`, `tc04_invalid_qr_error.png`, `tc05_m2_02_after_reload.png`
- `db_supabase_vouchers_312.png`
