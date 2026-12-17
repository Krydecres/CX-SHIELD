# Test Cases — SCRUM-360: [E9.1] Kiểm thử chức năng thu SĐT và gửi tin cảm ơn qua Zalo / SMS

- **Story:** SCRUM-146 [E9.1] Thu thập SĐT & Tự động Gửi Tin Cảm ơn kèm Voucher qua Zalo ZNS / SMS — màn M2-01
- **Task code:** SCRUM-275 (Dang Ngoc Chau)
- **Loại kiểm thử:** Kiểm thử chức năng (qa-bb, hộp đen, thủ công)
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
| TC-01 | Mở M2-01 Nhận ưu đãi | Mở /#/reward?businessId=<cơ sở thử> | Form SĐT + chọn kênh Zalo / SMS | Đúng | **PASS** | evidence/TC-01_PASS_man-nhan-uu-dai.jpg | — |
| TC-02 | SĐT sai định dạng (luồng sai) | Nhập 12345 → Nhận mã ưu đãi | Báo lỗi, không gửi | "Số điện thoại không hợp lệ (ví dụ 0901234567…)" | **PASS** | evidence/TC-02_PASS_sdt-sai.jpg | — |
| TC-03 | Cơ sở chưa cấu hình quà (luồng sai) | Nhập SĐT thử khi cơ sở chưa có quà | Báo chưa cấu hình | "Cơ sở chưa cấu hình chương trình ưu đãi." | **PASS** | evidence/TC-03_PASS_chua-cau-hinh-uu-dai.jpg | — |
| TC-04 | Nhận voucher và tin nhắn đến điện thoại | Tạo quà "QA Giam 10 phan tram" → nhập SĐT → Nhận | Có mã voucher, tin cảm ơn đến điện thoại | Có mã CX-7E1908 nhưng "Tin nhắn đang ở chế độ mô phỏng", không có tin nào được gửi. Không dùng số thật vì hệ thống chưa thể gửi | **FAIL** | evidence/TC-04_FAIL_tin-nhan-mo-phong.jpg | SCRUM-619 |
| TC-05 | Nhận lại cùng SĐT | Gửi lại cùng số | Trả lại mã cũ | Cùng mã CX-7E1908 | **PASS** | ../SCRUM-359/evidence/WB_api_claim.txt | — |
| TC-06 | Chủ cơ sở cài "gửi sau 15 phút" | Tìm màn cài thời gian gửi | Có màn cài đặt | Không có màn nào gọi reward-settings (chỉ cài được qua API) | **FAIL** | — | SCRUM-620 |
