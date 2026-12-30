# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-439 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-439` | **Story:** `SCRUM-171` | **Task code:** `SCRUM-301`
- **Script tự động:** `e2e/scrum_301_e20_3_voice_crm.spec.js`
- **Tích hợp CI:** Đã đăng ký vào `.github/workflows/smoke-test.yml`
- **Playwright (Supabase thật — retest 30/12 @ `dev@aa9ac74`):** **8/8 PASS × 3 lần chạy liên tiếp** (0 fail, 0 flake)
- **Playwright (CI `smoke` profile — không env token):** **5/5 PASS**, 3 skipped (Nhóm B cần env token)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 30/12/2026

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | **Done** (8/8 PASS × 3 lần liên tiếp trên Supabase thật + CI smoke 5/5 PASS) |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: POST đính kèm file ghi âm không token trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: DELETE gỡ file ghi âm không token trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET tải file ghi âm không token trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: Authorization Bearer rỗng trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: OWNER đính kèm file audio hợp lệ, tải xuống an toàn (`nosniff`) và gỡ tệp thành công | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_supabase_run_1.txt, run_2.txt, run_3.txt` |
| TC-07 | Playwright [Nhóm B]: Từ chối file sai định dạng (.txt) và thời lượng âm | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_supabase_run_1.txt, run_2.txt, run_3.txt` |
| TC-08 | Playwright [Nhóm B]: Thu ngân/Nhân viên và người ngoài bị chặn đính kèm/gỡ file (403/404) | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_supabase_run_1.txt, run_2.txt, run_3.txt` |

## 4. Đánh giá độ ổn định & Xác minh lại lỗi
- **SCRUM-638 (Highest — RETEST ĐẠT → Done):** Sau bản vá `aa9ac74` trên `dev` và Supabase thật, TC-06 (`POST /voice` → `GET /voice/download` kiểm `nosniff` → `DELETE /voice`) cùng toàn bộ 8/8 kịch bản Playwright đã PASS ổn định **3 lần chạy liên tiếp (Run 1: 8/8, Run 2: 8/8, Run 3: 8/8)** với 0 lỗi/flake.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI): 5/5 PASS, 3 skipped, 0 lỗi.
