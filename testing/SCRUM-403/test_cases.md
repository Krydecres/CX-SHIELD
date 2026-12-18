# Test Cases Kiểm Thử Tự Động (`qa-auto`) — SCRUM-403 [E10.3] Báo cáo doanh thu & chất lượng theo ca làm việc (D5-09)

- **Subtask QA:** `SCRUM-403` (Story `SCRUM-151`, Task code `SCRUM-289`, Dev: Nguyễn Minh Đức)
- **Tệp script tự động:** `e2e/scrum_289_e10_3_shift_report.spec.js`
- **Tích hợp CI:** `.github/workflows/smoke-test.yml` (chạy tự động Nhóm A trên `SPRING_PROFILES_ACTIVE=smoke`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## Danh sách Test Cases Tự Động (9 TCs)

| ID | Tên Test Case | Trạng thái | Bằng chứng log |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: GET shifts không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: POST shifts không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET shift-report không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: Authorization Bearer rỗng trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: CRUD ca ngày & ca qua đêm, chặn chồng giờ và trùng tên | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Khoảng ngày ngược (from > to) trả 400 | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Thu ngân bị chặn xem báo cáo doanh thu theo ca (403) | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-09 | Playwright [Nhóm B]: Người ngoài cơ sở bị chặn (403/404) | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
