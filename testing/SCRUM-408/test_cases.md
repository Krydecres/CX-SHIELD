# Test Cases Hộp Đen (`qa-bb`) — SCRUM-408 [E11.3] Bản tin tổng hợp AI định kỳ cho Chủ cơ sở (D5-04)

- **Subtask QA:** `SCRUM-408` (Story `SCRUM-154`, Task code `SCRUM-291`, Dev: Nguyễn Minh Đức, PR #117)
- **Màn hình / Phạm vi:** D5-04 (`/dashboard/ai-digest`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 20/12/2026 (retest trên ứng dụng chạy thật `:8080` + `:3000` + Supabase thật sau PR #141 `GeminiAiGateway` @ `dev@ccbd1e6`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-04 xem danh sách bản tin và cấu hình lịch gửi định kỳ | Đăng nhập `OWNER`, mở D5-04 trên `http://localhost:3000` | Hiển thị giao diện bản tin AI, tần suất, kênh gửi và danh sách người nhận thêm | Hiển thị đầy đủ, rõ ràng (cảnh báo `GEMINI_API_KEY` + `MAIL_HOST` chuẩn sau PR #141) | **PASS** | `TC-01_PASS_d5_04_gemini_gateway.png, TC-01_PASS_d5_04_ai_digest_owner.png` |
| TC-02 | Chủ cơ sở cập nhật và lưu cấu hình lịch gửi bản tin định kỳ | Bật lịch, chọn tần suất/kênh/mục nội dung và thêm email hợp lệ rồi lưu | Lưu thành công (200) và giữ nguyên sau khi tải lại trang | Lưu và tải lại chính xác từ Supabase | **PASS** | `TC-01_PASS_d5_04_gemini_gateway.png` |
| TC-03 | Tạo bản tin AI thật bằng Google Gemini API | Cấu hình `GEMINI_API_KEY` thật, bấm tạo bản tin kỳ trước trên D5-04 (`POST /ai/digests?send=false`) | Sinh nội dung bản tin từ Gemini API (HTTP 200) và hiển thị trong danh sách Bản tin đã tạo | Gemini (`gemini-3.5-flash-lite`) sinh thành công bản tin tuần `2026-W50` đủ các mục TỔNG QUAN / CHI NHÁNH / KHIẾU NẠI / ĐIỂM TÍCH CỰC / CẦN CHÚ Ý / ĐỀ XUẤT và lưu vào Supabase | **PASS** | `TC-03_PASS_d5_04_live_gemini_digest.png, TC-03_PASS_live_gemini_digest.txt` |
| TC-04 | Gửi email bản tin thật tới Chủ cơ sở & danh sách người nhận thêm | Kích hoạt gửi email bản tin qua SMTP | Email gửi thành công vào hộp thư đích | BLOCKED — thiếu biến môi trường `MAIL_HOST` / SMTP cấu hình gửi thư thật (theo Test Plan §2.2 & §6.4) | **BLOCKED** | `TC-01_PASS_d5_04_gemini_gateway.png, RETEST_gemini_gateway_probe.txt` |
| TC-05 | [Luồng lỗi] Lưu cấu hình với email người nhận thêm sai định dạng | Nhập `not-an-email` vào `extraRecipients` và lưu | Bị chặn HTTP 400 kèm thông báo email không hợp lệ | Chặn chính xác HTTP 400 | **PASS** | `TC-01_PASS_d5_04_ai_digest_owner.png` |
| TC-06 | [Luồng lỗi] Tạo bản tin khi chưa cấu hình `GEMINI_API_KEY` | Gọi `POST /ai/digests` khi thiếu key | Trả HTTP 503 `AI_NOT_CONFIGURED` thân thiện nhắc thêm `GEMINI_API_KEY`, không crash | Trả đúng HTTP 503 `AI_NOT_CONFIGURED` trên `GeminiAiGateway` | **PASS** | `RETEST_gemini_gateway_probe.txt, TC-01_PASS_d5_04_gemini_gateway.png` |
| TC-07 | [Luồng lỗi — Bảo mật] Quản lý chi nhánh (`BRANCH_MANAGER`) bị chặn mở D5-04 | Đăng nhập `BRANCH_MANAGER` và truy cập D5-04 trên trình duyệt | Màn hình từ chối truy cập rõ ràng (chỉ dành cho Chủ cơ sở) và API trả 403 | Hiển thị từ chối truy cập trên UI và chặn 403 ở API | **PASS** | `TC-07_PASS_d5_04_bm_denied.png` |
| TC-08 | [Luồng lỗi — Bảo mật] Thu ngân (`CS`) và người ngoài cơ sở bị chặn truy cập API bản tin | Gọi API bằng token `CS` và `OUTSIDER` | Trả HTTP 403/404 | Chặn chính xác 403/404 | **PASS** | `TC-07_PASS_d5_04_bm_denied.png` |
