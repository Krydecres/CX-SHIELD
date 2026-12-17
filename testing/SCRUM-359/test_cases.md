# Test Cases — SCRUM-359: [E9.1] Kiểm thử mã nguồn thu SĐT và gửi tin cảm ơn qua Zalo / SMS

- **Story:** SCRUM-146 [E9.1] Thu thập SĐT & Tự động Gửi Tin Cảm ơn kèm Voucher qua Zalo ZNS / SMS — màn M2-01
- **Task code:** SCRUM-275 (Dang Ngoc Chau)
- **Loại kiểm thử:** Kiểm thử mã nguồn (qa-wb, hộp trắng)
- **Phiên bản kiểm thử:** `dev` @ `e4e0112`
- **Người thực hiện:** Phạm Hữu Đức (nhận lại task từ Huynh Gia Phong ngày 15/12/2026)
- **Ngày thực hiện:** 16/12/2026

## 1. Điều kiện chuẩn bị

1. Backend `dev` cổng 8080 nối Supabase nhóm; web Flutter cổng 3000.
2. Cơ sở thử "QA Kiem Thu 1612" tạo qua màn thiết lập ban đầu bằng tài khoản thử Chủ cơ sở; thêm CN02, Quản lý chi nhánh (CN01) và Thu ngân (CN02) là tài khoản thử. Không đăng nhập Google hộ người dùng, không dùng dữ liệu thật.
3. Gọi API bằng `curl`, lưu request / response vào `evidence/*.txt` (thay Postman collection).

## 2. Danh sách test case

| ID | Tên test case | Các bước / cách kiểm tra | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| WB-01 | Unit test E9.1 | `./mvnw test`, `flutter test` | Đạt hết | ThankYouMessageSchedulerTest 4, ThankYouRewardControllerTest 2, ThankYouRewardServiceTest 10, ThankYouSettingsTest 4, Flutter m2_01_reward_screen_test 4 — đạt | **PASS** | evidence/WB_unit_tests.txt | — |
| WB-02 | Kiểm tra đầu vào API công khai | SĐT sai, kênh EMAIL, cơ sở không tồn tại | 400 / 404 | 400 phone / channel; 404 BUSINESS_NOT_FOUND | **PASS** | evidence/WB_api_claim.txt | — |
| WB-03 | Nhận lại cùng SĐT, chuẩn hoá +84, giới hạn tần suất | Gửi lại 0900001612 (ZALO) và +84900001612 (SMS) | Trả lại đúng mã cũ, không cấp voucher mới | Cùng mã CX-7E1908, cùng customerId; khoá theo SĐT + giới hạn tần suất có trong code | **PASS** | evidence/WB_api_claim.txt | — |
| WB-04 | Bộ gửi tin Zalo / SMS | Đọc `ThankYouSender`, `DemoThankYouSender`, `ThankYouMessageScheduler` | Có tích hợp nhà cung cấp khi có cấu hình | Chỉ có bộ gửi mô phỏng; có cấu hình vẫn trả "chưa kết nối"; tin PENDING thử lại mãi | **FAIL** | evidence/WB_api_claim.txt | SCRUM-619 |
| WB-05 | Thời điểm gửi chỉ theo cấu hình của chủ cơ sở | Gửi `delayMinutes: 525600` vào API công khai | Bỏ qua giá trị từ khách | scheduledAt = 1 năm sau | **FAIL** | evidence/WB_api_claim.txt | SCRUM-620 |
| WB-06 | API cấu hình thời gian gửi | PUT reward-settings: 2000 phút (OWNER), 5 phút (Thu ngân) | 400 / 403 | 400 "tối đa 1440 phút"; 403 | **PASS** | evidence/WB_api_claim.txt | — |
| WB-07 | Hẹn giờ gửi theo cấu hình 15 phút | Đặt 15 phút rồi nhận ưu đãi | scheduledAt = now + 15 phút, PENDING | 12:14 → 12:29, PENDING | **PASS** | evidence/WB_api_claim.txt | — |
