# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-394 [E11.1] AI phân loại phản hồi theo chủ đề & báo cáo nguyên nhân gốc (D5-03)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-394` | **Story:** `SCRUM-152` | **Task code:** `SCRUM-286`
- **Script tự động:** `e2e/scrum_286_e11_1_ai_feedback_topics.spec.js`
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
| TC-01 | Playwright [Nhóm A]: GET topics không token trả 401 | **PASS** | `testing/SCRUM-394/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: POST topics không token trả 401 | **PASS** | `testing/SCRUM-394/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET feedback-topics không token trả 401 | **PASS** | `testing/SCRUM-394/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: POST analyze không token trả 401 | **PASS** | `testing/SCRUM-394/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: POST root-cause-reports không token trả 401 | **PASS** | `testing/SCRUM-394/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: OWNER lấy danh mục chủ đề mặc định, thêm và tắt chủ đề mới | **PASS** | `testing/SCRUM-394/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Thiếu ANTHROPIC_API_KEY khi gọi analyze trả 503 rõ ràng; báo cáo tháng tương lai bị chặn 400 | **PASS** | `testing/SCRUM-394/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Thu ngân và người ngoài cơ sở bị chặn truy cập AI phân tích (403/404) | **PASS** | `testing/SCRUM-394/evidence/AUTO_playwright_supabase_run_1..3.txt` |

## 4. Đánh giá độ ổn định & Lỗi phát hiện
- Không phát hiện lỗi / không flaky qua 3 lần chạy liên tiếp.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI) với 0 lỗi.
