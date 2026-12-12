# Test Cases — SCRUM-321: [E20.1] Kiểm thử chức năng nút ghi âm góp ý

- **Story cha:** SCRUM-169 (`[E20.1] Nút ghi âm góp ý`)
- **Task code liên quan:** SCRUM-262 (Dev: Long Quốc Cường)
- **Loại kiểm thử:** Kiểm thử chức năng thủ công thật trên ứng dụng đang chạy (`qa-bb`)
- **Môi trường:** `origin/dev@b913764`, Backend `http://localhost:8080`, Flutter Web `http://localhost:3000`, CSDL Supabase Postgres thật, trình duyệt Chromium (đã cấp quyền `microphone`).
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 12/12/2026

| Mã TC | Tiền điều kiện | Các bước thực hiện | Dữ liệu nhập | Kết quả mong đợi | Kết quả thực tế | Pass/Fail | Bằng chứng / Bug |
|---|---|---|---|---|---|---|---|
| TC-BB-321-01 | Mở `http://localhost:3000/#/s/MC-B04` | 1. Bấm 2 sao → mở màn M1-04<br>2. Kiểm tra hiển thị form góp ý, nút Micro, link đăng Google công khai, thông báo reCAPTCHA ẩn | QR=`MC-B04`, Rating=`2` | Màn M1-04 hiển thị đầy đủ chủ đề, ô nhập góp ý (`0/1000`), nút `"Nói vào Micro (Chuyển giọng nói thành chữ)"`, nút `"Đăng đánh giá công khai lên Google"` | Hiển thị đầy đủ các thành phần trên M1-04 | PASS | `tc01_m1_04_mic_visible.png` |
| TC-BB-321-02 | Đang ở M1-04, trình duyệt đã cấp quyền microphone | 1. Bấm nút `"Nói vào Micro (Chuyển giọng nói thành chữ)"`<br>2. Kiểm tra ghi âm, nút dừng & nghe lại đoạn ghi âm<br>3. Đối chiếu cột `voice_record_url` trong `public.feedbacks` | Click Micro trên Chrome Web | Ghi âm thật từ micro, có chỉ báo đang ghi âm, nghe lại được đoạn ghi âm và lưu `voice_record_url` vào Supabase | Không có trình ghi âm tệp audio hay nút nghe lại; khi bấm nút trên Chrome Web giao diện không đổi trạng thái ghi âm; cột `voice_record_url` trên toàn bộ bảng `public.feedbacks` đều là `NULL` | FAIL | `tc02_mic_clicked.png`, `db_supabase_feedbacks_321.png` — **SCRUM-601** |
| TC-BB-321-03 | Đang ở M1-04, ô góp ý để trống | 1. Không nhập nội dung góp ý<br>2. Cuộn xuống bấm `"Gửi Góp Ý Riêng Tới Quản Lý"` | Nội dung=`""` | Chặn gửi form và hiển thị thông báo validation yêu cầu nhập nội dung | Hiển thị chính xác thông báo `"Vui lòng nhập nội dung góp ý để cơ sở cải thiện"`, không gửi request rỗng | PASS | `tc03_empty_validation.png` |
| TC-BB-321-04 | Nhập nội dung góp ý hợp lệ và gửi từ M1-04 | 1. Nhập nội dung góp ý hợp lệ<br>2. Bấm `"Gửi Góp Ý Riêng Tới Quản Lý"` | Nội dung hợp lệ | Gửi thành công và lưu vào `public.feedbacks` | Bị lỗi HTTP `500 INTERNAL_ERROR` do `RecaptchaService.verify()` ném `IllegalStateException` (reCAPTCHA chưa cấu hình key trên `.env`) | FAIL | Liên kết **SCRUM-598** (`Highest`) |
