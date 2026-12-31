# Test Cases Hộp Đen (`qa-bb`) — SCRUM-393 [E11.1] AI phân loại phản hồi theo chủ đề & báo cáo nguyên nhân gốc (D5-03)

- **Subtask QA:** `SCRUM-393` (Story `SCRUM-152`, Task code `SCRUM-286`, Dev: Nguyễn Minh Đức, PR #116)
- **Màn hình / Phạm vi:** D5-03 (`/dashboard/ai-feedback`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 20/12/2026 (retest trên ứng dụng chạy thật `:8080` + `:3000` + Supabase thật sau PR #141 `GeminiAiGateway` @ `dev@ccbd1e6`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-03 xem tổng quan phân tích phản hồi AI và danh mục chủ đề mặc định | Đăng nhập `OWNER`, mở D5-03 trên `http://localhost:3000` | Hiển thị chủ đề mặc định, bộ lọc và khung báo cáo nguyên nhân gốc | Hiển thị sạch, tiếng Việt nhất quán (đã cập nhật cảnh báo `GEMINI_API_KEY` sau PR #141) | **PASS** | `TC-01_PASS_d5_03_gemini_gateway.png, TC-01_PASS_d5_03_ai_feedback.png` |
| TC-02 | Thêm chủ đề tùy chỉnh mới và tắt/bật trạng thái hoạt động | Thêm chủ đề mới rồi tắt hoạt động trên D5-03 / API | Lưu và cập nhật trạng thái chính xác trên Supabase | Thao tác CRUD chủ đề thành công | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-03 | Xem danh sách phản hồi đã phân loại theo chủ đề (`GET /ai/feedback-topics`) | Mở danh sách phản hồi theo chủ đề trên D5-03 | Tải danh sách thành công (HTTP 200), hiển thị trạng thái rỗng rõ ràng khi chưa có dữ liệu AI | Hiển thị mượt, không lỗi | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-04 | Chạy phân tích AI thật với Google Gemini API và sinh báo cáo nguyên nhân gốc thật | Cấu hình `GEMINI_API_KEY` thật, bấm phân tích phản hồi và lập báo cáo nguyên nhân gốc tháng `2026-12` trên D5-03 | Gọi Gemini API thành công (HTTP 200/201), gán nhãn `· AI` cho 3/3 góp ý tiêu cực và lưu báo cáo nguyên nhân gốc tháng `2026-12` vào Supabase | Gemini (`gemini-3.5-flash-lite`) phân loại chính xác 3/3 góp ý (`labeled=3, remaining=0`) và sinh báo cáo nguyên nhân gốc tháng `2026-12` hiển thị đầy đủ trên UI D5-03 | **PASS** | `TC-04_PASS_a_d5_03_live_gemini_topics.png, TC-04_PASS_b_d5_03_live_gemini_report.png, TC-04_PASS_live_gemini_analyze_and_report.txt` |
| TC-05 | Quản lý chi nhánh truy cập màn D5-03 trong phạm vi chi nhánh mình | Đăng nhập `BRANCH_MANAGER`, gọi API xem chủ đề & phân loại | Truy cập được dữ liệu trong phạm vi cho phép | Hoạt động đúng phạm vi | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-06 | [Luồng lỗi] Gọi phân tích AI khi chưa cấu hình `GEMINI_API_KEY` | Gọi `POST /ai/feedback-topics/analyze` khi không có key | Trả HTTP 503 `AI_NOT_CONFIGURED` thông báo rõ chưa cấu hình `GEMINI_API_KEY` (không trả 500) | Trả đúng HTTP 503 rõ ràng trên `GeminiAiGateway` | **PASS** | `RETEST_gemini_gateway_probe.txt, TC-01_PASS_d5_03_gemini_gateway.png` |
| TC-07 | [Luồng lỗi] Chặn tạo báo cáo nguyên nhân gốc cho tháng trong tương lai | Gọi `POST /ai/root-cause-reports` với tháng tương lai | Trả HTTP 400 báo lỗi tháng không hợp lệ | Chặn chính xác HTTP 400 | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`) và người ngoài cơ sở bị chặn truy cập tính năng AI | Gọi các endpoint `/ai/*` bằng token `CS` và `OUTSIDER` | Bị chặn HTTP 403/404 | Chặn đúng phân quyền | **PASS** | `TC-01_PASS_d5_03_ai_feedback.png` |
