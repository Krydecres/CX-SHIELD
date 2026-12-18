# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-518 [E34.1] Trình tạo khảo sát linh hoạt & mẫu ngành (D6-07 / M6-01)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-518` | **Story:** `SCRUM-472` | **Task code:** `SCRUM-488`
- **Script tự động:** `e2e/scrum_488_e34_1_survey_builder.spec.js`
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
| TC-01 | Playwright [Nhóm A]: GET danh sách khảo sát không token trả 401 | **PASS** | `testing/SCRUM-518/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: POST tạo từ mẫu ngành không token trả 401 | **PASS** | `testing/SCRUM-518/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `testing/SCRUM-518/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: Public GET form với UUID không tồn tại trả 404 | **PASS** | `testing/SCRUM-518/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: Public POST submit với UUID không tồn tại trả 404 | **PASS** | `testing/SCRUM-518/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: Lấy 4 mẫu ngành, tạo từ mẫu FNB, mở & nộp M6-01 kèm NPS 0-10 (ẩn câu điều kiện) rồi xóa mẫu | **PASS** | `testing/SCRUM-518/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Validation 422 khi câu trắc nghiệm < 2 lựa chọn | **PASS** | `testing/SCRUM-518/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: RBAC — Thu ngân chỉ xem được danh sách (200), bị chặn tạo/xóa (403); Outsider bị chặn (403) | **PASS** | `testing/SCRUM-518/evidence/AUTO_playwright_supabase_run_1..3.txt` |

## 4. Đánh giá độ ổn định & Lỗi phát hiện
- Không phát hiện lỗi / không flaky qua 3 lần chạy liên tiếp.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI) với 0 lỗi.
