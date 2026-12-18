# Test Cases Kiểm Thử Tự Động (`qa-auto`) — SCRUM-418 [E25.2] Trang đích giới thiệu & nhận voucher khách mới (M2-04)

- **Subtask QA:** `SCRUM-418` (Story `SCRUM-181`, Task code `SCRUM-294`, Dev: Dong Gun Lê Ngô)
- **Tệp script tự động:** `e2e/scrum_294_e25_2_referral_landing.spec.js` và `frontend/test/m2_04_referral_landing_automation_test.dart`
- **Tích hợp CI:** `.github/workflows/smoke-test.yml` (chạy tự động Nhóm A trên `SPRING_PROFILES_ACTIVE=smoke`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## Danh sách Test Cases Tự Động (13 TCs)

| ID | Tên Test Case | Trạng thái | Bằng chứng log |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: Mở mã giới thiệu không tồn tại trả 404 REFERRAL_NOT_FOUND | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: Mã giới thiệu sai định dạng ký tự đặc biệt trả 422 INVALID_REFERRAL_CODE | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: Nhận voucher với SĐT rỗng trả 422 PHONE_REQUIRED | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: Nhận voucher với SĐT sai định dạng VN trả 422 INVALID_PHONE | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: Nhận voucher với SĐT hợp lệ nhưng mã không tồn tại trả 404 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: Mở link giới thiệu công khai không cần đăng nhập tăng lượt click trong DB | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Chặn tự giới thiệu bằng chính SĐT người mời (422 SELF_REFERRAL_NOT_ALLOWED) | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Nhận voucher khách mới thành công và gọi lại cùng SĐT (+84/0) trả idempotent | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-FE-01 | Flutter Widget: Tải trang M2-04 thành công hiển thị thương hiệu, người mời và ưu đãi | **PASS** | `AUTO_flutter_run_1..3.txt` |
| TC-FE-02 | Flutter Widget: Luồng sai — mã giới thiệu rỗng báo lỗi ngay không gọi API | **PASS** | `AUTO_flutter_run_1..3.txt` |
| TC-FE-03 | Flutter Widget: Luồng sai — validate SĐT rỗng và sai định dạng chặn gửi API | **PASS** | `AUTO_flutter_run_1..3.txt` |
| TC-FE-04 | Flutter Widget: Luồng sai — tự giới thiệu (422) hiện thông báo lỗi | **PASS** | `AUTO_flutter_run_1..3.txt` |
| TC-FE-05 | Flutter Widget: Nhận voucher thành công hiện mã REF-XXXXXX và thẻ QR voucher | **PASS** | `AUTO_flutter_run_1..3.txt` |
