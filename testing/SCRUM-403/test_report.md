# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-403 [E10.3] Báo cáo doanh thu & chất lượng theo ca làm việc (D5-09)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-403` | **Story:** `SCRUM-151` | **Task code:** `SCRUM-289`
- **Script tự động:** `e2e/scrum_289_e10_3_shift_report.spec.js`
- **Tích hợp CI:** Đã đăng ký vào `.github/workflows/smoke-test.yml`
- **Playwright (Supabase thật):** 9/9 PASS × 3 lần liên tiếp (Supabase thật)
- **Playwright (CI `smoke` profile — không env token):** 5/5 PASS, 4 skipped (Nhóm B cần env token)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **9** | **9** | **0** | **0** | In Review |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: GET shifts không token trả 401 | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: POST shifts không token trả 401 | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET shift-report không token trả 401 | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: Authorization Bearer rỗng trả 401 | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: CRUD ca ngày & ca qua đêm, chặn chồng giờ và trùng tên | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Khoảng ngày ngược (from > to) trả 400 | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Thu ngân bị chặn xem báo cáo doanh thu theo ca (403) | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-09 | Playwright [Nhóm B]: Người ngoài cơ sở bị chặn (403/404) | **PASS** | `testing/SCRUM-403/evidence/AUTO_playwright_supabase_run_1..3.txt` |

## 4. Đánh giá độ ổn định & Lỗi phát hiện
- Không phát hiện lỗi / không flaky qua 3 lần chạy liên tiếp.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI) với 0 lỗi.
