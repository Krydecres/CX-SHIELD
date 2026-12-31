# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-418 [E25.2] Trang đích giới thiệu & nhận voucher khách mới (M2-04)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-418` | **Story:** `SCRUM-181` | **Task code:** `SCRUM-294`
- **Script tự động:** `e2e/scrum_294_e25_2_referral_landing.spec.js` và `frontend/test/m2_04_referral_landing_automation_test.dart`
- **Tích hợp CI:** Đã đăng ký vào `.github/workflows/smoke-test.yml`
- **Playwright (Supabase thật):** 8/8 PASS × 3 lần liên tiếp (Supabase thật)
- **Playwright (CI `smoke` profile — không env token):** 5/5 PASS, 3 skipped (Nhóm B cần env token)
- **Flutter Widget Automation (3 lần liên tiếp):** 5/5 PASS × 3 lần liên tiếp (Flutter Widget)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (retest trên `dev@ccbd1e6`)

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **13** | **13** | **0** | **0** | Done |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: Mở mã giới thiệu không tồn tại trả 404 REFERRAL_NOT_FOUND | **PASS** | `testing/SCRUM-418/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: Mã giới thiệu sai định dạng ký tự đặc biệt trả 422 INVALID_REFERRAL_CODE | **PASS** | `testing/SCRUM-418/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: Nhận voucher với SĐT rỗng trả 422 PHONE_REQUIRED | **PASS** | `testing/SCRUM-418/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: Nhận voucher với SĐT sai định dạng VN trả 422 INVALID_PHONE | **PASS** | `testing/SCRUM-418/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: Nhận voucher với SĐT hợp lệ nhưng mã không tồn tại trả 404 | **PASS** | `testing/SCRUM-418/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: Mở link giới thiệu công khai không cần đăng nhập tăng lượt click trong DB | **PASS** | `testing/SCRUM-418/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Chặn tự giới thiệu bằng chính SĐT người mời (422 SELF_REFERRAL_NOT_ALLOWED) | **PASS** | `testing/SCRUM-418/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Nhận voucher khách mới thành công và gọi lại cùng SĐT (+84/0) trả idempotent | **PASS** | `testing/SCRUM-418/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-FE-01 | Flutter Widget: Tải trang M2-04 thành công hiển thị thương hiệu, người mời và ưu đãi | **PASS** | `testing/SCRUM-418/evidence/AUTO_flutter_run_1..3.txt` |
| TC-FE-02 | Flutter Widget: Luồng sai — mã giới thiệu rỗng báo lỗi ngay không gọi API | **PASS** | `testing/SCRUM-418/evidence/AUTO_flutter_run_1..3.txt` |
| TC-FE-03 | Flutter Widget: Luồng sai — validate SĐT rỗng và sai định dạng chặn gửi API | **PASS** | `testing/SCRUM-418/evidence/AUTO_flutter_run_1..3.txt` |
| TC-FE-04 | Flutter Widget: Luồng sai — tự giới thiệu (422) hiện thông báo lỗi | **PASS** | `testing/SCRUM-418/evidence/AUTO_flutter_run_1..3.txt` |
| TC-FE-05 | Flutter Widget: Nhận voucher thành công hiện mã REF-XXXXXX và thẻ QR voucher | **PASS** | `testing/SCRUM-418/evidence/AUTO_flutter_run_1..3.txt` |

## 4. Đánh giá độ ổn định & Lỗi phát hiện
- Không phát hiện lỗi / không flaky qua 3 lần chạy liên tiếp.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI) với 0 lỗi.
