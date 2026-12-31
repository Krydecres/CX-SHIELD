# Test Cases Hộp Đen (`qa-bb`) — SCRUM-417 [E25.2] Trang đích giới thiệu & nhận voucher khách mới (M2-04)

- **Subtask QA:** `SCRUM-417` (Story `SCRUM-181`, Task code `SCRUM-294`, Dev: Dong Gun Lê Ngô, PR #100 (bổ sung #119))
- **Màn hình / Phạm vi:** M2-04 (`/r/:code`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 20/12/2026 (retest trên ứng dụng chạy thật `:8080` + `:3000` + Supabase thật @ `dev@ccbd1e6`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Mở link giới thiệu công khai `/r/QA252CN01` trên trình duyệt không cần đăng nhập | Truy cập `http://localhost:3000/#/r/QA252CN01` ở trạng thái chưa đăng nhập | Hiển thị tên thương hiệu `QA Sprint3 1812`, tên người mời, mô tả ưu đãi và ô nhập SĐT | Hiển thị đúng giao diện M2-04, tiếng Việt nhất quán | **PASS** | `TC-01_PASS_m2_04_landing.png` |
| TC-02 | Khách mới nhập SĐT hợp lệ và bấm Nhận ưu đãi | Nhập SĐT mới chưa từng claim và bấm nút Nhận ưu đãi trên M2-04 | Trả mã voucher `REF-XXXXXX`, hiển thị thẻ voucher & mã QR để khách dùng tại quầy | Nhận thành công mã `REF-XXXXXX` và hiện QR trên màn hình | **PASS** | `TC-02_PASS_m2_04_claimed_voucher.png` |
| TC-03 | Gọi lại nhận ưu đãi cùng SĐT định dạng `+84` / `0` (idempotent) | Nhập lại cùng SĐT khách mới với đầu `+84` | Không phát trùng voucher mới, trả lại đúng voucher đã nhận | Idempotent đúng, không sinh bản ghi voucher trùng | **PASS** | `TC-01_PASS_supabase_db.txt` |
| TC-04 | Xác minh ghi nhận lượt click và `converted_at` trong DB Supabase | Kiểm tra bảng `referral_clicks` sau khi mở link và claim | Có bản ghi click tăng và `converted_at` khác null | Ghi nhận click và `converted_at` chính xác trên Supabase | **PASS** | `TC-01_PASS_supabase_db.txt` |
| TC-05 | Xác minh trạng thái `referrals.status` chuyển `CONVERTED` trên Supabase | Truy vấn bảng `referrals` theo mã `QA1912CN1` sau khi khách mới nhận voucher trên M2-04 | `referrals.status = CONVERTED` | Đã sửa ở PR #133 (`SCRUM-636`): UI M2-04 cấp mã `REF-3F8TN7` và `referrals.status` trên Supabase chuyển sang `CONVERTED` | **PASS** | `TC-05_PASS_retest_m2_04_claimed.png, TC-01_PASS_supabase_db.txt` |
| TC-06 | [Luồng lỗi] Chặn tự giới thiệu bằng chính SĐT của người mời | Nhập SĐT của người mời `referrer` và bấm nhận ưu đãi | Hệ thống từ chối (422 `SELF_REFERRAL_NOT_ALLOWED`) và báo lỗi rõ ràng | Chặn thành công với HTTP 422 và thông báo tiếng Việt rõ | **PASS** | `TC-01_PASS_supabase_db.txt` |
| TC-07 | [Luồng lỗi] Validate SĐT rỗng và SĐT sai định dạng Việt Nam | Để trống SĐT hoặc nhập `12345` rồi gửi | Chặn gửi và hiển thị lỗi validate (`PHONE_REQUIRED` / `INVALID_PHONE`) | Báo lỗi chính xác cả trên UI và API (422) | **PASS** | `TC-01_PASS_m2_04_landing.png` |
| TC-08 | [Luồng lỗi] Mở link với mã giới thiệu không tồn tại (`/r/NOTEXIST999`) | Truy cập `http://localhost:3000/#/r/NOTEXIST999` | Hiển thị trạng thái không tìm thấy (404 `REFERRAL_NOT_FOUND`), không trắng trang/crash | Hiển thị thông báo lỗi rõ ràng, không vỡ layout | **PASS** | `TC-08_PASS_invalid_code_404.png` |
