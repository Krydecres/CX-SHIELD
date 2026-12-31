# Test Cases Kiểm Thử Tự Động (`qa-auto`) — SCRUM-394 [E11.1] AI phân loại phản hồi theo chủ đề & báo cáo nguyên nhân gốc (D5-03)

- **Subtask QA:** `SCRUM-394` (Story `SCRUM-152`, Task code `SCRUM-286`, Dev: Nguyễn Minh Đức)
- **Tệp script tự động:** `e2e/scrum_286_e11_1_ai_feedback_topics.spec.js`
- **Tích hợp CI:** `.github/workflows/smoke-test.yml` (chạy tự động Nhóm A trên `SPRING_PROFILES_ACTIVE=smoke`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## Danh sách Test Cases Tự Động (8 TCs)

| ID | Tên Test Case | Trạng thái | Bằng chứng log |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: GET topics không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: POST topics không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET feedback-topics không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: POST analyze không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: POST root-cause-reports không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: OWNER lấy danh mục chủ đề mặc định, thêm và tắt chủ đề mới | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Thiếu ANTHROPIC_API_KEY khi gọi analyze trả 503 rõ ràng; báo cáo tháng tương lai bị chặn 400 | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Thu ngân và người ngoài cơ sở bị chặn truy cập AI phân tích (403/404) | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
