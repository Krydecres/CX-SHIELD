# Test Cases — SCRUM-369: [E21.1] Kiểm thử chức năng kênh đánh giá theo ngành

- **Story:** SCRUM-172 [E21.1] Tùy biến Kênh Điều hướng Đánh giá theo Ngành hàng — màn D3-08
- **Task code:** SCRUM-278 (Dang Ngoc Chau)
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
| TC-01 | Mở D3-08 | Mở /#/funnel/review-platforms | Hiện 5 kênh: Google Maps, TripAdvisor, Fanpage, Bing Maps, Apple Maps | Đúng | **PASS** | evidence/TC-01_PASS_man-D3-08.jpg | — |
| TC-02 | Bật kênh nhưng thiếu URL (luồng sai) | Bật Fanpage, để trống URL → Lưu | Báo lỗi | "Kênh "Fanpage" đang bật phải có URL đánh giá hợp lệ…" | **PASS** | evidence/TC-02_PASS_thieu-url.jpg | — |
| TC-03 | Tổng tỷ lệ 140% (luồng sai) | TripAdvisor 100 + Fanpage 40 → Lưu | Báo lỗi tổng phải 100% | "…phải bằng 100% (hiện tại: 140%)." | **PASS** | evidence/TC-03_PASS_tong-140.jpg | — |
| TC-04 | Lưu TripAdvisor 60% + Fanpage 40% | Sửa TripAdvisor 60 → Lưu | Lưu thành công | "Đã lưu cấu hình kênh đánh giá đa nền tảng." | **PASS** | evidence/TC-04_PASS_luu-60-40.jpg | — |
| TC-05 | Cấu hình cho chi nhánh thứ 2 | Chọn CN02 ở thanh trên cùng | Tải cấu hình CN02 | Vẫn hiện cấu hình CN01 | **FAIL** | evidence/TC-05_FAIL_chon-CN02-van-hien-CN01.jpg | SCRUM-621 |
| TC-06 | Chấm 5 sao trên link khảo sát, nút mở đúng trang kênh | Mở /#/survey?qr=MC-1EB194BB → 5 sao | Nút và chữ nêu đúng kênh, link đúng kênh | Link TripAdvisor đúng nhưng tiêu đề / nút ghi "Google Maps" | **FAIL** | evidence/TC-06_FAIL_nhan-google-nhung-link-tripadvisor.jpg | SCRUM-622 |
| TC-07 | Phân bổ theo tỷ lệ 60 / 40 | 40 lượt chấm 5 sao qua API | Xấp xỉ 24 / 16 | 29 TripAdvisor / 11 Fanpage (p ≈ 0,11 — trong dao động ngẫu nhiên) | **PASS** | evidence/TC-07_api_ty-le-40-lan.txt | — |
| TC-08 | Lưu D3-08 với kênh GOOGLE có sẵn | Kênh "GOOGLE" có sẵn → mở D3-08 → Lưu (không sửa) | Không đổi dữ liệu | Tên đổi thành "Google Maps" → mất thống kê Google | **FAIL** | ../SCRUM-368/evidence/WB_doi-ten-GOOGLE.txt | SCRUM-623 |
