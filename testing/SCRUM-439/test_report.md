# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-439 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-439` | **Story:** `SCRUM-171` | **Task code:** `SCRUM-301`
- **Script tự động:** `e2e/scrum_301_e20_3_voice_crm.spec.js`
- **Tích hợp CI:** Đã đăng ký vào `.github/workflows/smoke-test.yml`
- **Playwright (Supabase thật — retest 20/12 @ `dev@ccbd1e6`):** 7/8 PASS, 1 BLOCKED (TC-06 gặp HTTP 403 từ SCRUM-638 do `REVOKE ALL ON compensation_requests FROM authenticated`)
- **Playwright (CI `smoke` profile — không env token):** 5/5 PASS, 3 skipped (Nhóm B cần env token)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **7** | **0** | **1** | Blocked (TC-06 bị chặn bởi bug Highest SCRUM-638; CI smoke 5/5 PASS) |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: POST đính kèm file ghi âm không token trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1.txt` |
| TC-02 | Playwright [Nhóm A]: DELETE gỡ file ghi âm không token trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1.txt` |
| TC-03 | Playwright [Nhóm A]: GET tải file ghi âm không token trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1.txt` |
| TC-04 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1.txt` |
| TC-05 | Playwright [Nhóm A]: Authorization Bearer rỗng trả 401 | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1.txt` |
| TC-06 | Playwright [Nhóm B]: OWNER đính kèm file audio hợp lệ, tải xuống an toàn và gỡ tệp thành công | **BLOCKED** | `testing/SCRUM-439/evidence/AUTO_playwright_supabase_run_1.txt (403 bởi SCRUM-638)` |
| TC-07 | Playwright [Nhóm B]: Từ chối file sai định dạng (.txt) và thời lượng âm | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_supabase_run_1.txt` |
| TC-08 | Playwright [Nhóm B]: Thu ngân/Nhân viên và người ngoài bị chặn đính kèm/gỡ file (403/404) | **PASS** | `testing/SCRUM-439/evidence/AUTO_playwright_supabase_run_1.txt` |

## 4. Đánh giá độ ổn định & Lỗi phát hiện
- **SCRUM-638 (Highest — Blocker — RETEST CHƯA ĐẠT, chuyển lại `To Do`):** TC-06 (`POST /voice` đính kèm file `.wav` hợp lệ) trên Supabase trả HTTP 403 (trước đó 502) do `ComplaintRepository.findTickets` chạy bằng `db.user(token)` (`authenticated`) nhưng `n6_e31_1_compensation_delivery.sql` đã `REVOKE ALL ON compensation_requests FROM authenticated`. Nhóm A CI smoke (5/5) và các TC bảo mật/validation (TC-07, TC-08) đều PASS.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI) với 0 lỗi.
