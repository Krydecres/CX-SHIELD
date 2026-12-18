# Test Cases Hộp Đen (`qa-bb`) — SCRUM-517 [E34.1] Trình tạo khảo sát linh hoạt & mẫu ngành (D6-07 / M6-01)

- **Subtask QA:** `SCRUM-517` (Story `SCRUM-472`, Task code `SCRUM-488`, Dev: Dong Gun Lê Ngô, PR #106)
- **Màn hình / Phạm vi:** D6-07 (`/dashboard/settings/surveys`) & M6-01 (`/s/:templateId`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (ứng dụng chạy thật `:8080` + `:3000` + Supabase thật)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chủ cơ sở mở D6-07 xem danh sách khảo sát và 4 mẫu ngành có sẵn | Đăng nhập `OWNER`, mở D6-07 trên `http://localhost:3000` | Hiển thị đủ 4 mẫu ngành (F&B, Bán lẻ, Spa/Thẩm mỹ, Khách sạn) và nút Tạo từ mẫu | Hiển thị đầy đủ 4 preset rõ ràng | **PASS** | `TC-01_PASS_d6_07_presets.png` |
| TC-02 | Tạo mới khảo sát từ mẫu ngành F&B trên UI D6-07 | Bấm chọn mẫu F&B và tạo mới trên D6-07 | Tạo thành công khảo sát F&B, hiện trong danh sách khảo sát kèm các câu hỏi & NPS | Tạo thành công và hiển thị ngay trên giao diện | **PASS** | `TC-02_PASS_d6_07_created_fnb.png` |
| TC-03 | Mở link khảo sát công khai M6-01 không cần đăng nhập và nộp NPS 0–10 | Mở form công khai từ mẫu vừa tạo, chọn điểm NPS và nộp | Nộp thành công (201), lưu kết quả vào Supabase | Nộp thành công, xử lý câu hỏi điều kiện đúng | **PASS** | `TC-02_PASS_d6_07_created_fnb.png` |
| TC-04 | Chỉnh sửa và xóa mẫu khảo sát không sử dụng | Cập nhật tiêu đề/câu hỏi rồi xóa mẫu thử nghiệm | Cập nhật và xóa sạch khỏi danh sách & DB | Hoạt động mượt, sạch dữ liệu | **PASS** | `TC-02_PASS_d6_07_created_fnb.png` |
| TC-05 | Thu ngân xem được danh sách khảo sát (chỉ đọc) | Gọi `GET /survey-templates` bằng token `CS` | Trả HTTP 200 danh sách khảo sát | Đúng quyền chỉ đọc cho Thu ngân | **PASS** | `TC-02_PASS_d6_07_created_fnb.png` |
| TC-06 | [Luồng lỗi] Chặn tạo câu trắc nghiệm có ít hơn 2 lựa chọn | Gửi câu hỏi `SINGLE_CHOICE` chỉ có 1 lựa chọn | Từ chối HTTP 422 kèm thông báo lỗi | Chặn đúng HTTP 422 | **PASS** | `TC-01_PASS_d6_07_presets.png` |
| TC-07 | [Luồng lỗi] Mở hoặc nộp khảo sát công khai với UUID không tồn tại | Gọi `GET`/`POST` public với UUID giả `00000000-...` | Trả HTTP 404 rõ ràng, không crash | Trả đúng HTTP 404 | **PASS** | `TC-01_PASS_d6_07_presets.png` |
| TC-08 | [Luồng lỗi] Thu ngân cố tạo/xóa khảo sát hoặc Outsider truy cập | Gọi `POST`/`DELETE` bằng `CS` và `GET` bằng `OUTSIDER` | Trả HTTP 403 | Chặn phân quyền chính xác | **PASS** | `TC-01_PASS_d6_07_presets.png` |
