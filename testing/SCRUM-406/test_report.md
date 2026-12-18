# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-406 [E11.2] KPI & bảng đua chi nhánh / nhân viên (D5-05)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-406` | **Story:** `SCRUM-153` | **Task code:** `SCRUM-290`
- **Script tự động:** `e2e/scrum_290_e11_2_kpi_leaderboard.spec.js`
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
| TC-01 | Playwright [Nhóm A]: GET settings không token trả 401 | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: PUT settings không token trả 401 | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET leaderboard không token trả 401 | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: POST announce không token trả 401 | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: OWNER xem & lưu cấu hình KPI hợp lệ và chặn trọng số không hợp lệ (400 KPI_WEIGHT_INVALID) | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Xem bảng đua tuần/tháng (tuần bắt đầu từ Thứ Hai) & kiểm tra công bố bảng đua | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Nhân viên/Thu ngân xem được bảng đua chi nhánh mình nhưng bị chặn sửa cấu hình & công bố (403) | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-09 | Playwright [Nhóm B]: Người ngoài cơ sở bị chặn (403/404) | **PASS** | `testing/SCRUM-406/evidence/AUTO_playwright_supabase_run_1..3.txt` |

## 4. Đánh giá độ ổn định & Lỗi phát hiện
- Không phát hiện lỗi / không flaky qua 3 lần chạy liên tiếp.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI) với 0 lỗi.
