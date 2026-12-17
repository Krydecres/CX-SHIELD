# Test Cases — SCRUM-368: [E21.1] Kiểm thử mã nguồn kênh đánh giá theo ngành

- **Story:** SCRUM-172 [E21.1] Tùy biến Kênh Điều hướng Đánh giá theo Ngành hàng — màn D3-08
- **Task code:** SCRUM-278 (Dang Ngoc Chau)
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
| WB-01 | Unit test E21.1 | `./mvnw test`, `flutter test` | Có test service, controller / phân quyền, màn D3-08 | ReviewPlatformRepositoryTest 2, ReviewPlatformServiceTest 6, SurveyServiceMultiPlatformTest 3 đạt; KHÔNG có test controller và widget test D3-08 | **FAIL** | evidence/WB_unit_tests.txt | SCRUM-623 |
| WB-02 | Tỷ lệ một kênh > 100 | PUT routingWeightPercent 150 | 400 | 400 VALIDATION_ERROR | **PASS** | evidence/WB_api_validation.txt | — |
| WB-03 | Lỗi kiểm tra trong service (tổng ≠ 100, nền tảng lạ, URL ftp) | PUT 90%, "Zalo", "ftp://x" | 400 kèm thông báo | 500 "Đã xảy ra lỗi máy chủ" (ResponseStatusException không được xử lý) | **FAIL** | evidence/WB_api_validation.txt, evidence/WB_log_500.txt | SCRUM-623 |
| WB-04 | URL chỉ có "https://" | PUT reviewDirectUrl "https://" | 400 | 200, đã lưu | **FAIL** | evidence/WB_api_validation.txt | SCRUM-623 |
| WB-05 | Quyền xem chi nhánh không được giao | GET kênh của CN02 bằng Quản lý CN01, CN01 bằng Thu ngân CN02 | 403 / 404, không lộ dữ liệu | Không lộ dữ liệu (RLS) nhưng trả 500 | **FAIL** | ../SCRUM-354/evidence/TC-06_api_phan-quyen.txt | SCRUM-623 |
| WB-06 | Tương thích tên kênh GOOGLE đang có | Tạo kênh "GOOGLE" → lưu D3-08 không đổi gì | Giữ "GOOGLE" (GoogleMetricsSnapshotJob lọc theo tên này) | Bị đổi thành "Google Maps" | **FAIL** | evidence/WB_doi-ten-GOOGLE.txt | SCRUM-623 |
| WB-07 | Lưu cấu hình thay toàn bộ kênh của chi nhánh | PUT chỉ TripAdvisor 60 + Fanpage 40 khi Google đang bật 100 | Google bị tắt, tổng đang bật = 100% | Google vẫn bật → tổng 200%, khách vẫn bị dẫn sang Google | **FAIL** | ../SCRUM-370/evidence/AUTO_playwright_co-token-lan1.txt | SCRUM-628 |
| WB-08 | Chọn kênh theo trọng số | Đọc `selectWeightedPlatform`; 40 lượt chấm 5 sao | Phân bổ theo tỷ lệ | 29 / 11 với cấu hình 60 / 40 (χ² ≈ 2,6, p ≈ 0,11) | **PASS** | ../SCRUM-369/evidence/TC-07_api_ty-le-40-lan.txt | — |
