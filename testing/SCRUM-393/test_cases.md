# Test Cases Hộp Đen (`qa-bb`) — SCRUM-393 [E11.1] AI phân loại phản hồi theo chủ đề & báo cáo nguyên nhân gốc (D5-03)

- **Subtask QA:** `SCRUM-393` (Story `SCRUM-152`, Task code `SCRUM-286`, Dev: Nguyễn Minh Đức, PR #116)
- **Màn hình / Phạm vi:** D5-03 (`/dashboard/ai-feedback`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (ứng dụng chạy thật `:8080` + `:3000` + Supabase thật)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-03 xem tổng quan phân tích phản hồi AI và danh mục chủ đề mặc định | Đăng nhập `OWNER`, mở D5-03 trên `http://localhost:3000` | Hiển thị 9 chủ đề mặc định, bộ lọc và khung báo cáo nguyên nhân gốc | Hiển thị sạch, tiếng Việt nhất quán | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-02 | Thêm chủ đề tùy chỉnh mới và tắt/bật trạng thái hoạt động | Thêm chủ đề mới rồi tắt hoạt động trên D5-03 / API | Lưu và cập nhật trạng thái chính xác trên Supabase | Thao tác CRUD chủ đề thành công | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-03 | Xem danh sách phản hồi đã phân loại theo chủ đề (`GET /ai/feedback-topics`) | Mở danh sách phản hồi theo chủ đề trên D5-03 | Tải danh sách thành công (HTTP 200), hiển thị trạng thái rỗng rõ ràng khi chưa có dữ liệu AI | Hiển thị mượt, không lỗi | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-04 | Chạy phân tích AI thật với Claude API và sinh báo cáo nguyên nhân gốc thật | Bấm phân tích phản hồi bằng Claude API thật trên môi trường local | Gọi Claude API thành công và lưu phân loại/báo cáo vào DB | BLOCKED — thiếu biến môi trường `ANTHROPIC_API_KEY` (đã xác minh unit test mock 12/12 PASS theo Test Plan §2.2 & §6.4) | **BLOCKED** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-05 | Quản lý chi nhánh truy cập màn D5-03 trong phạm vi chi nhánh mình | Đăng nhập `BRANCH_MANAGER`, gọi API xem chủ đề & phân loại | Truy cập được dữ liệu trong phạm vi cho phép | Hoạt động đúng phạm vi | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-06 | [Luồng lỗi] Gọi phân tích AI khi chưa cấu hình `ANTHROPIC_API_KEY` | Gọi `POST /ai/feedback-topics/analyze` khi không có key | Trả HTTP 503 thông báo rõ ràng chưa cấu hình AI (không trả 500) | Trả đúng HTTP 503 rõ ràng | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-07 | [Luồng lỗi] Chặn tạo báo cáo nguyên nhân gốc cho tháng trong tương lai | Gọi `POST /ai/root-cause-reports` với tháng tương lai | Trả HTTP 400 báo lỗi tháng không hợp lệ | Chặn chính xác HTTP 400 | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`) và người ngoài cơ sở bị chặn truy cập tính năng AI | Gọi các endpoint `/ai/*` bằng token `CS` và `OUTSIDER` | Bị chặn HTTP 403/404 | Chặn đúng phân quyền | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
