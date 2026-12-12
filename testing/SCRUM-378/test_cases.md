# Test Cases — SCRUM-378: [E25.1] Kiểm thử chức năng link giới thiệu sau khảo sát

- **Story cha:** SCRUM-180 (`[E25.1] Link giới thiệu sau khảo sát`)
- **Task code liên quan:** SCRUM-281 (Dev: Dang Ngoc Chau)
- **Loại kiểm thử:** Kiểm thử chức năng thủ công thật trên ứng dụng đang chạy (`qa-bb`)
- **Môi trường:** `origin/dev@b913764`, Backend `http://localhost:8080`, Flutter Web `http://localhost:3000`, CSDL Supabase Postgres thật, 2 ngữ cảnh trình duyệt độc lập (giả lập 2 thiết bị: người giới thiệu và bạn bè mở link).
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 12/12/2026

| Mã TC | Tiền điều kiện | Các bước thực hiện | Dữ liệu nhập | Kết quả mong đợi | Kết quả thực tế | Pass/Fail | Bằng chứng / Bug |
|---|---|---|---|---|---|---|---|
| TC-BB-378-01 | Mở `http://localhost:3000/#/s/QR-56fb70`, hoàn tất chọn 5 sao (M1-02) | 1. Cuộn xuống bấm `"Giới thiệu bạn bè (M2-03)"`<br>2. Kiểm tra link giới thiệu hiển thị trên M2-03<br>3. Đối chiếu bảng `public.referrals` | QR=`QR-56fb70`, Rating=`5` | Tạo bản ghi mới trong `public.referrals`, hiển thị link chia sẻ kèm nút sao chép / chia sẻ | Màn M2-03 báo lỗi đỏ `"Không kết nối được cơ sở dữ liệu, vui lòng thử lại."`; API `POST /api/v1/surveys/{sessionId}/referral` trả **HTTP 502** do lỗi `PGRST100: Tên bảng/cột không hợp lệ: referralCode`; bảng `public.referrals` có **0 dòng** | FAIL | `tc01_m1_02_referral_entry.png`, `tc01_m2_03_referral_screen.png`, `db_supabase_referrals_378.png` — **SCRUM-599** |
| TC-BB-378-02 | Ngữ cảnh trình duyệt thứ 2 (giả lập máy bạn bè mở link chia sẻ) | 1. Mở `http://localhost:3000/#/s/QR-56fb70?ref=TEST-REF-DEMO`<br>2. Chấm 5 sao hoàn tất khảo sát | URL có `?ref=TEST-REF-DEMO` | Mở được trang khảo sát, chấm sao thành công và ghi nhận chuyển đổi khi mã `ref` hợp lệ | Trang khảo sát mở và chấm 5 sao bình thường (`200 OK`), nhưng không thể kiểm thử chuyển đổi mã thật vì `TC-BB-378-01` bị chặn bởi `SCRUM-599` (không sinh được mã giới thiệu) | BLOCKED | `tc02_friend_opens_ref_link.png`, `tc02_friend_completed_5star.png` (chặn bởi **SCRUM-599**) |
| TC-BB-378-03 | Đường dẫn chứa mã giới thiệu không tồn tại | 1. Mở `http://localhost:3000/#/s/QR-56fb70?ref=INVALID_REF_999` | `?ref=INVALID_REF_999` | Không làm vỡ trang khảo sát, khách vẫn đánh giá bình thường | Trang khảo sát mở bình thường (`200 OK`), không crash UI | PASS | `tc03_invalid_ref_resilience.png` |
