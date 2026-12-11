# Test Cases — SCRUM-499: [E32.1] Kiểm thử chức năng bật 2FA, đổi mật khẩu và khôi phục tài khoản

- **Story:** SCRUM-466 [E32.1] Xác thực Hai lớp (2FA), Đổi mật khẩu & Khôi phục Tài khoản — màn D6-01
- **Task code:** SCRUM-482 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
- **Loại kiểm thử:** Kiểm thử chức năng (qa-bb, hộp đen, thủ công)
- **Phiên bản kiểm thử:** `dev` @ `bbd8164`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 10/12/2026

## 1. Điều kiện chuẩn bị

1. Backend `dev` cổng 8080 với `backend/.env` nhóm; web Flutter cổng 3000 (`--dart-define-from-file=config/app.json`).
2. Tài khoản `pdu***@gmail.com` (Google, OWNER Krydecres Stores). Nhóm chưa có tài khoản PLATFORM_ADMIN thử nghiệm (duy nhất là tài khoản của Hiếu), nên quyền PLATFORM_ADMIN được cấp **chỉ trên backend máy kiểm thử** qua `CXSHIELD_PLATFORM_ADMIN_EMAILS=<email tài khoản kiểm thử>` (cấu hình `cxshield.platform.admin-emails` có sẵn trong code). Ca kiểm tra chặn người không có quyền chạy lại khi tắt cấu hình này.
3. Gọi API bằng `curl`, lưu nguyên request / response vào `evidence/*.txt` (thay Postman collection: lệnh chạy lại được y hệt).
4. Dữ liệu thử tạo trên Supabase nhóm (thuê bao thử, domain thử, ghi đè cờ, phiên hỗ trợ) đều đã xoá / trả lại sau kiểm thử; audit_logs được giữ làm bằng chứng.

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Chức năng | Mở màn D6-01 hiển thị trạng thái 2FA và chu kỳ mật khẩu | Đăng nhập OWNER | 1. Mở /#/settings/security | Thấy "Chưa bật 2FA", nút Bật 2FA, chu kỳ 90 ngày, ngày đổi gần nhất / hạn tiếp theo | "Chưa bật 2FA"; "Còn 54 ngày", đổi gần nhất 03/11/2026, hạn 01/02/2027 (đúng 90 ngày) | **PASS** | evidence/TC-01_PASS.jpg | — |
| TC-02 | Chức năng | Bấm Bật 2FA hiển thị mã QR và khoá bí mật | TC-01 | 1. Bấm "Bật 2FA" | Hiện QR, khoá bí mật, ô nhập mã 6 số | Đúng như mong đợi | **PASS** | evidence/TC-02_PASS.jpg | — |
| TC-03 | Chức năng | Nhập mã OTP sai khi bật 2FA (luồng sai) | TC-02 | 1. Nhập 000000<br>2. Bấm "Xác nhận bật" | Từ chối, thông báo tiếng Việt | Từ chối đúng nhưng banner tiếng Anh "Invalid TOTP code entered" | **FAIL** | evidence/TC-03_FAIL.jpg | SCRUM-586 |
| TC-04 | Chức năng | Mật khẩu mới dưới 10 ký tự (giá trị biên, luồng sai) | Form Đổi mật khẩu | 1. Mật khẩu mới `abc`<br>2. Cập nhật | Báo lỗi, không gọi API | "Mật khẩu mới cần tối thiểu 10 ký tự", không có request | **PASS** | evidence/TC-04_PASS_a.jpg, evidence/TC-04_PASS_b.png | — |
| TC-05 | Chức năng | Nhập lại mật khẩu không khớp (luồng sai) | Form Đổi mật khẩu | 1. Mới `QaKiemThu2026`, nhập lại `abc` | Báo lỗi | "Mật khẩu nhập lại không khớp." | **PASS** | evidence/TC-05_PASS.jpg | — |
| TC-06 | Chức năng | Mật khẩu hiện tại sai (luồng sai) | Form Đổi mật khẩu | 1. Hiện tại sai, mới hợp lệ, nhập lại khớp<br>2. Cập nhật | Từ chối, mật khẩu không đổi | `POST /security/password/verify` 400 "Mật khẩu hiện tại không đúng."; mật khẩu không đổi. Banner hiện ở đầu trang, ngoài tầm nhìn (ghi vào SCRUM-586) | **PASS** | evidence/TC-06_PASS.jpg, evidence/TC-06_network.txt | — |
| TC-07 | Chức năng | Huỷ bật 2FA dọn sạch trạng thái | TC-03 | 1. Bấm "Huỷ"<br>2. Xem `auth.mfa_factors` | Factor chưa xác minh bị gỡ, banner lỗi mất | Factor `unverified` còn lại, banner lỗi còn. Đã xoá factor bằng SQL | **FAIL** | evidence/TC-07_FAIL.jpg, evidence/TC-07_supabase.txt | SCRUM-586 |
| TC-08 | Chức năng | Bật 2FA bằng mã đúng, nhận 8 mã dự phòng | Tài khoản thử riêng | 1. Quét QR / nhập mã đúng<br>2. Xác nhận | Bật 2FA, hiện 8 mã dự phòng, `two_factor_settings.enabled_at` có giá trị | Chưa chạy: nhóm chưa có tài khoản thử riêng; không bật 2FA trên tài khoản thật của người kiểm thử khi chưa có đồng ý riêng | **BLOCKED** | — | — |
| TC-09 | Chức năng | Đăng nhập lại phải nhập mã 2FA / mã dự phòng (chuyển trạng thái) | TC-08 | 1. Đăng xuất, đăng nhập<br>2. Nhập mã / mã dự phòng | Vào được sau khi nhập mã; mã dự phòng dùng 1 lần | Phụ thuộc TC-08 | **BLOCKED** | — | — |
| TC-10 | Chức năng | Khôi phục tài khoản qua SMS OTP | Tài khoản có SĐT, nhà cung cấp SMS | 1. Quên mật khẩu → nhập email<br>2. Nhập OTP SMS | Nhận SMS, đặt lại được mật khẩu | Backend chưa cấu hình nhà cung cấp SMS, mọi tài khoản đều chưa có SĐT → luôn rơi về kênh EMAIL | **BLOCKED** | evidence/api-02_recovery-email-enumeration.txt (thư mục SCRUM-498) | — |
| TC-11 | Chức năng | Quên mật khẩu qua email | Đăng xuất, hộp thư thử | 1. Màn đăng nhập → Quên mật khẩu<br>2. Mở email | Nhận email đặt lại mật khẩu | Chưa chạy: cần tài khoản thử có hộp thư riêng (không đăng xuất / đặt lại mật khẩu tài khoản thật) | **BLOCKED** | — | — |
