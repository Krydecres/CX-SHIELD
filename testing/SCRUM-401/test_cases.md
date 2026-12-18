# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-401 [E10.3] Báo cáo doanh thu & chất lượng theo ca làm việc (D5-09)

- **Subtask QA:** `SCRUM-401` (Story `SCRUM-151`, Task code `SCRUM-289`, Dev: Nguyễn Minh Đức, PR #112)
- **Màn hình / Phạm vi:** D5-09 (`/dashboard/reports/shifts`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (trên nhánh `dev` commit `54799fc`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E10.3 | Chạy `ShiftMatcherTest`, `ShiftServiceTest`, `ShiftReportServiceTest` và `shift_report_screen_test.dart` | 100% unit test PASS | BE 14/14 PASS, FE 3/3 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra CRUD cấu hình ca làm việc (ca ngày + ca qua đêm 22:00–06:00) | Gọi POST/GET/PUT/DELETE `/api/v1/branches/{branchId}/shifts` trên Supabase thật | Tạo, liệt kê, sửa và xóa ca thành công (kể cả ca qua đêm) | Đều thành công, tách khung giờ qua đêm chính xác | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra validation chặn ca chồng giờ, trùng tên và khoảng ngày ngược (`from > to`) | Tạo ca trùng khung giờ/tên; gọi `shift-report` với `from > to` | Chặn HTTP 400/409 rõ ràng | Chặn đúng HTTP 400/409 | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra RBAC & cô lập cơ sở cho `OWNER`, `BM`, `CS`, `OUTSIDER` | Gọi `shift-report` và `POST shifts` bằng cả 4 vai trò | OWNER/BM truy cập đúng phạm vi; Thu ngân (`CS`) bị chặn 403; Outsider bị chặn 403/404 | Phân quyền chặt chẽ, không rò rỉ dữ liệu | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) và cảnh báo log nhẹ | Chạy `flutter analyze --no-pub` và kiểm tra log backend | 0 lỗi phân tích tĩnh; ghi nhận khuyến nghị thêm enum `SHIFT_DELETED` vào `AuditLogService` (không chặn) | 0 issues phân tích tĩnh | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #112 | Tạo `SCRUM-401_E10_3.postman_collection.json` và review `ShiftMatcher`/`ShiftService`/`ShiftReportService` | Collection đủ CRUD + báo cáo + lỗi; logic múi giờ Asia/Ho_Chi_Minh chính xác | Đạt yêu cầu, không có lỗi nghiêm trọng | **PASS** | `../postman/SCRUM-401_E10_3.postman_collection.json` |
