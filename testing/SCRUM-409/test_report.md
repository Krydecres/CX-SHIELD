# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-409 [E11.3] Bản tin tổng hợp AI định kỳ cho Chủ cơ sở (D5-04)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-409` | **Story:** `SCRUM-154` | **Task code:** `SCRUM-291`
- **Script tự động:** `e2e/scrum_291_e11_3_ai_digest.spec.js`
- **Tích hợp CI:** Đã đăng ký vào `.github/workflows/smoke-test.yml`
- **Playwright (Supabase thật):** 8/8 PASS × 3 lần liên tiếp (Supabase thật)
- **Playwright (CI `smoke` profile — không env token):** 5/5 PASS, 3 skipped (Nhóm B cần env token)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | In Review |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: GET digests không token trả 401 | **PASS** | `testing/SCRUM-409/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: POST tạo bản tin không token trả 401 | **PASS** | `testing/SCRUM-409/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET settings không token trả 401 | **PASS** | `testing/SCRUM-409/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: PUT settings không token trả 401 | **PASS** | `testing/SCRUM-409/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `testing/SCRUM-409/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: OWNER đọc & lưu cấu hình bản tin hợp lệ và chặn email sai định dạng (400) | **PASS** | `testing/SCRUM-409/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Thiếu ANTHROPIC_API_KEY khi tạo bản tin trả 503 AI_NOT_CONFIGURED | **PASS** | `testing/SCRUM-409/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Chỉ Chủ cơ sở được truy cập — Quản lý chi nhánh, Thu ngân và Outsider bị chặn 403/404 | **PASS** | `testing/SCRUM-409/evidence/AUTO_playwright_supabase_run_1..3.txt` |

## 4. Đánh giá độ ổn định & Lỗi phát hiện
- Không phát hiện lỗi / không flaky qua 3 lần chạy liên tiếp.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI) với 0 lỗi.
