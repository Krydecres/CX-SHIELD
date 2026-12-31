# Test Cases Kiểm Thử Tự Động (`qa-auto`) — SCRUM-406 [E11.2] KPI & bảng đua chi nhánh / nhân viên (D5-05)

- **Subtask QA:** `SCRUM-406` (Story `SCRUM-153`, Task code `SCRUM-290`, Dev: Nguyễn Minh Đức)
- **Tệp script tự động:** `e2e/scrum_290_e11_2_kpi_leaderboard.spec.js`
- **Tích hợp CI:** `.github/workflows/smoke-test.yml` (chạy tự động Nhóm A trên `SPRING_PROFILES_ACTIVE=smoke`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## Danh sách Test Cases Tự Động (9 TCs)

| ID | Tên Test Case | Trạng thái | Bằng chứng log |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: GET settings không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: PUT settings không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: GET leaderboard không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: POST announce không token trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: OWNER xem & lưu cấu hình KPI hợp lệ và chặn trọng số không hợp lệ (400 KPI_WEIGHT_INVALID) | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Xem bảng đua tuần/tháng (tuần bắt đầu từ Thứ Hai) & kiểm tra công bố bảng đua | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Nhân viên/Thu ngân xem được bảng đua chi nhánh mình nhưng bị chặn sửa cấu hình & công bố (403) | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-09 | Playwright [Nhóm B]: Người ngoài cơ sở bị chặn (403/404) | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
