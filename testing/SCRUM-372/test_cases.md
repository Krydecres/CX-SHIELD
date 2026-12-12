# Test Cases — SCRUM-372: [E19.3] Kiểm thử chức năng tích hợp reCAPTCHA v3

- **Story cha:** SCRUM-168 (`[E19.3] Tích hợp reCAPTCHA v3`)
- **Task code liên quan:** SCRUM-279 (Dev: Dang Ngoc Chau)
- **Loại kiểm thử:** Kiểm thử chức năng thủ công thật trên ứng dụng đang chạy (`qa-bb`)
- **Môi trường:** `origin/dev@b913764`, Backend `http://localhost:8080`, Flutter Web `http://localhost:3000`, CSDL Supabase Postgres thật, trình duyệt Chromium (cửa sổ thường & cửa sổ ẩn danh).
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 12/12/2026

| Mã TC | Tiền điều kiện | Các bước thực hiện | Dữ liệu nhập | Kết quả mong đợi | Kết quả thực tế | Pass/Fail | Bằng chứng / Bug |
|---|---|---|---|---|---|---|---|
| TC-BB-372-01 | Cửa sổ trình duyệt thường, mở `http://localhost:3000/#/s/MC-B04` | 1. Chọn 2 sao → mở M1-04<br>2. Nhập góp ý hợp lệ<br>3. Bấm `"Gửi Góp Ý Riêng Tới Quản Lý"`<br>4. Đối chiếu bảng `public.feedbacks` | `"QA SCRUM-372 test reCAPTCHA trinh duyet thuong 12/12"` | Người dùng thật gửi góp ý thành công (HTTP 200), không bị chặn oan, lưu điểm reCAPTCHA trong DB | `POST /api/v1/feedbacks` trả **HTTP 500 `INTERNAL_ERROR`** (`RecaptchaService.verify: Hệ thống xác minh reCAPTCHA chưa được cấu hình đúng`); không có dòng mới nào trong `public.feedbacks` và bảng chưa có cột `recaptcha_score` | FAIL | `tc01_normal_before_submit.png`, `tc01_normal_submitted.png`, `db_supabase_feedbacks_372.png` — **SCRUM-598** |
| TC-BB-372-02 | Cửa sổ ẩn danh mới (context trắng hoàn toàn, không cookie/storage), mở `http://localhost:3000/#/s/MC-B04` | 1. Chọn 3 sao → mở M1-04<br>2. Nhập góp ý hợp lệ<br>3. Bấm `"Gửi Góp Ý Riêng Tới Quản Lý"`<br>4. Đối chiếu bảng `public.feedbacks` | `"QA SCRUM-372 test reCAPTCHA an danh incognito 12/12"` | Người dùng thật trên cửa sổ ẩn danh gửi góp ý bình thường (HTTP 200) và lưu điểm reCAPTCHA | `POST /api/v1/feedbacks` trả **HTTP 500 `INTERNAL_ERROR`** tương tự cửa sổ thường; không lưu được góp ý | FAIL | `tc02_incognito_submitted.png`, `db_supabase_feedbacks_372.png` — **SCRUM-598** |
| TC-BB-372-03 | Đang ở M1-04 | 1. Kiểm tra hiển thị thông báo reCAPTCHA ẩn dưới form M1-04 | Mở M1-04 | Hiển thị thông báo bảo vệ bởi reCAPTCHA ẩn rõ ràng, không cản trở thao tác | Hiển thị rõ dòng `"Bảo vệ bởi reCAPTCHA ẩn • Tuân thủ chính sách Google Review"` | PASS | `tc01_normal_before_submit.png` |
