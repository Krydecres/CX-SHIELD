# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-516 [E34.1] Trình tạo khảo sát linh hoạt & mẫu ngành (D6-07 / M6-01)

- **Subtask QA:** `SCRUM-516` (Story `SCRUM-472`, Task code `SCRUM-488`, Dev: Dong Gun Lê Ngô, PR #106)
- **Màn hình / Phạm vi:** D6-07 (`/dashboard/settings/surveys`) & M6-01 (`/s/:templateId`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (trên nhánh `dev` commit `54799fc`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E34.1 | Chạy `SurveyBuilderServiceTest` và `survey_builder_test.dart` | 100% unit test PASS | BE 3/3 PASS, FE 3/3 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra lấy 4 mẫu ngành (`FNB`, `RETAIL`, `SPA`, `HOTEL`) & tạo mẫu khảo sát từ preset | Gọi `GET /survey-templates/presets` và `POST /survey-templates/from-preset` trên Supabase | Trả đủ 4 mẫu ngành chuẩn; tạo mới trả 201 kèm danh sách câu hỏi và điều kiện rẽ nhánh | Tạo thành công, trả đầy đủ câu hỏi và `npsEnabled` | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra biểu mẫu công khai `GET /public/surveys/{id}` và `POST /public/surveys/{id}/submit` kèm NPS 0–10 & rẽ nhánh | Mở form công khai không cần đăng nhập và nộp câu trả lời kèm `npsScore` (bỏ qua câu điều kiện bị ẩn) | Trả 200/201 và lưu câu trả lời thành công lên Supabase | Nộp form công khai thành công, xử lý rẽ nhánh chính xác | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra validation 422 (< 2 lựa chọn trắc nghiệm), 404 UUID không tồn tại và RBAC (`CS` chỉ xem) | Tạo câu trắc nghiệm 1 lựa chọn; gọi public UUID giả; gọi POST/DELETE bằng token `CS` và `OUTSIDER` | Trả 422 khi < 2 lựa chọn; 404 với UUID không tồn tại; CS xem 200 nhưng tạo/xóa 403; Outsider 403 | Tất cả luồng lỗi và RBAC chính xác | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho D6-07 và M6-01 | Chạy `flutter analyze --no-pub` | 0 lỗi phân tích tĩnh | 0 issues | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #106 | Tạo `SCRUM-516_E34_1.postman_collection.json` và review `SurveyBuilderService` | Collection đầy đủ preset/CRUD/public/error; không phát hiện lỗi | Đạt yêu cầu, sẵn sàng merge | **PASS** | `../postman/SCRUM-516_E34_1.postman_collection.json` |
