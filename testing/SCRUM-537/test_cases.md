# Test Cases — SCRUM-537: [E36.2] Kiểm thử mã nguồn chỉ số doanh thu SaaS

- **Story:** SCRUM-479 [E36.2] Bảng điều khiển Doanh thu & Chỉ số Tăng trưởng SaaS (MRR / Churn / ARPU) — màn D6-11
- **Task code:** SCRUM-495 (Hiếu Vũ Đức)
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
| WB-01 | Unit test E36.2 | `./mvnw test`, `flutter test` | Đạt hết | SaasMetricsServiceTest 6, PlatformControllersSecurityTest 16, Flutter e36_2_saas_metrics_test 3 — đạt | **PASS** | evidence/WB_unit_tests.txt | — |
| WB-02 | Chỉ PLATFORM_ADMIN | Gọi API không token / tài khoản thường | 401 / 403 PLATFORM_ADMIN_REQUIRED | Đúng | **PASS** | ../SCRUM-539/evidence/AUTO_playwright_co-token-lan1.txt | — |
| WB-03 | Tham số biên | months 1 / 3 / 12 / 24 / abc; kênh ZALO; cơ sở không tồn tại | Kẹp 3–12; 400; 400; 404 | months 3 / 3 / 12 / 12; abc 400; INVALID_CHANNEL 400; TENANT_NOT_FOUND 404 | **PASS** | evidence/WB_api_saas.txt | — |
| WB-04 | MRR quy đổi tháng / năm, bỏ PENDING, LIFETIME | Unit test sẵn có + đọc mã | Năm ÷ 12, PENDING / LIFETIME không tính | Đúng (cùng tháng thanh toán) | **PASS** | evidence/WB_unit_tests.txt | — |
| WB-05 | MRR các tháng sau khoản thanh toán năm | Unit test thăm dò: thuê bao năm trả 10/2026, xem 12/2026 | MRR 12/2026 = 100.000 | MRR 11/2026 và 12/2026 = 0 | **FAIL** | evidence/WB_probe_saas_metrics.txt, evidence/QaProbeSaasMetricsTest.java.txt | SCRUM-625 |
| WB-06 | Nhật ký gán kênh bán ghi giá trị trước | Unit test thăm dò + đối chiếu audit_logs thật | before_data = kênh cũ | before_data = kênh mới | **FAIL** | evidence/WB_probe_saas_metrics.txt | SCRUM-626 |
| WB-07 | Tỷ lệ rời bỏ dòng tổng hợp và từng dòng | Đọc `summarize` và `build` | Cùng công thức | Tổng hợp: churned/(churned+active); từng dòng: churned/activeStart (ghi chú trong SCRUM-625) | **PASS** | — | SCRUM-625 (ghi chú) |
