# Test Cases Kiểm Thử Tự Động (`qa-auto`) — SCRUM-409 [E11.3] Bản tin tổng hợp AI định kỳ cho Chủ cơ sở (D5-04)

- **Subtask QA:** `SCRUM-409` (Story `SCRUM-154`, Task code `SCRUM-291`, Dev: Nguyễn Minh Đức)
- **Tệp script tự động:** `e2e/scrum_291_e11_3_ai_digest.spec.js`
- **Tích hợp CI:** `.github/workflows/smoke-test.yml` (chạy tự động Nhóm A trên `SPRING_PROFILES_ACTIVE=smoke`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## Danh sách Test Cases Tự Động (8 TCs)

| ID | Tên Test Case | Trạng thái | Bằng chứng log |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: GET digests không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: POST tạo bản tin không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET settings không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: PUT settings không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: OWNER đọc & lưu cấu hình bản tin hợp lệ và chặn email sai định dạng (400) | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Thiếu ANTHROPIC_API_KEY khi tạo bản tin trả 503 AI_NOT_CONFIGURED | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Chỉ Chủ cơ sở được truy cập — Quản lý chi nhánh, Thu ngân và Outsider bị chặn 403/404 | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
