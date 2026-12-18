# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-392 [E11.1] AI phân loại phản hồi theo chủ đề & báo cáo nguyên nhân gốc (D5-03)

- **Subtask QA:** `SCRUM-392` (Story `SCRUM-152`, Task code `SCRUM-286`, Dev: Nguyễn Minh Đức, PR #116)
- **Màn hình / Phạm vi:** D5-03 (`/dashboard/ai-feedback`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (trên nhánh `dev` commit `54799fc`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E11.1 (bao gồm mock Claude AI gateway) | Chạy `ClaudeAiGatewayTest`, `FeedbackTopicAiServiceTest` và `ai_feedback_screen_test.dart` | 100% unit test PASS | BE 12/12 PASS, FE 3/3 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra quản lý danh mục chủ đề mặc định (9 chủ đề) và thêm/tắt chủ đề tùy chỉnh | Gọi `GET/POST/PUT /ai/topics` trên Supabase thật | Tự khởi tạo 9 chủ đề mặc định, thêm và tắt chủ đề mới thành công | Hoạt động chính xác trên Supabase | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra xử lý an toàn khi thiếu `ANTHROPIC_API_KEY` và chặn báo cáo tháng tương lai | Gọi `POST /ai/feedback-topics/analyze` khi chưa cấu hình key và `POST /ai/root-cause-reports` với tháng tương lai | Thiếu key trả 503 rõ ràng (không crash 500); tháng tương lai trả 400 | Trả đúng HTTP 503 và HTTP 400 | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra phân quyền cho `OWNER`, `BM`, `CS`, `OUTSIDER` | Gọi các endpoint AI bằng 4 vai trò | OWNER/BM truy cập đúng phạm vi; Thu ngân (`CS`) và Outsider bị chặn 403/404 | Phân quyền chính xác | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho D5-03 | Chạy `flutter analyze --no-pub` | 0 lỗi phân tích tĩnh | 0 issues | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #116 | Tạo `SCRUM-392_E11_1.postman_collection.json` và review `FeedbackTopicAiService`/`ClaudeAiGateway` | Collection đủ luồng topics/analyze/root-cause/RBAC; không lộ API key ra log | Đạt yêu cầu, sẵn sàng merge | **PASS** | `../postman/SCRUM-392_E11_1.postman_collection.json` |
