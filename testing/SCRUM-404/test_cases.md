# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-404 [E11.2] KPI & bảng đua chi nhánh / nhân viên (D5-05)

- **Subtask QA:** `SCRUM-404` (Story `SCRUM-153`, Task code `SCRUM-290`, Dev: Nguyễn Minh Đức, PR #113)
- **Màn hình / Phạm vi:** D5-05 (`/dashboard/kpi-leaderboard`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (trên nhánh `dev` commit `54799fc`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E11.2 | Chạy `KpiServiceTest`, `ChannelBroadcasterTest` và `kpi_leaderboard_screen_test.dart` | 100% unit test PASS | BE 11/11 PASS, FE 3/3 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra đọc/lưu cấu hình KPI (`GET/PUT /kpi/settings`) và chuẩn hóa trọng số | Gọi GET/PUT với cấu hình hợp lệ (reviewRate=40, satisfaction=35, complaintResolution=25) và cấu hình trọng số = 0 | Hợp lệ trả 200; trọng số toàn 0 trả 400 `KPI_WEIGHT_INVALID` | Đúng cả luồng hợp lệ và validation 400 `KPI_WEIGHT_INVALID` | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra bảng đua tuần/tháng (tuần bắt đầu từ Thứ Hai) & công bố bảng đua | Gọi `GET /kpi/leaderboard?period=week|month` và `POST /kpi/leaderboard/announce` | Trả đúng khoảng ngày tuần bắt đầu Thứ Hai; khi chưa đủ dữ liệu trả 400 `KPI_NO_DATA`, khi có dữ liệu công bố trả 200 | Chính xác logic ngày tuần và mã phản hồi | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra RBAC cho `OWNER`, `BM`, `CS` và `OUTSIDER` | Gọi xem bảng đua, sửa cấu hình KPI và công bố bảng đua với 4 vai trò | CS xem được bảng đua chi nhánh mình (200) nhưng bị chặn PUT settings & POST announce (403); Outsider 403/404 | Phân quyền đúng thiết kế | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) và log backend | Chạy `flutter analyze --no-pub` và kiểm tra log backend | 0 lỗi phân tích tĩnh; ghi nhận khuyến nghị thêm enum `KPI_SETTINGS_UPDATED` vào `AuditLogService` (không chặn) | 0 issues phân tích tĩnh | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #113 | Đối chiếu `SCRUM-404_E11_2.postman_collection.json` và review `KpiService` | Collection đủ luồng chính + lỗi; công thức điểm KPI & thưởng rõ ràng | Đạt yêu cầu, sẵn sàng merge | **PASS** | `../postman/SCRUM-404_E11_2.postman_collection.json` |
