# Test Cases — SCRUM-538: [E36.2] Kiểm thử chức năng chỉ số doanh thu SaaS

- **Story:** SCRUM-479 [E36.2] Bảng điều khiển Doanh thu & Chỉ số Tăng trưởng SaaS (MRR / Churn / ARPU) — màn D6-11
- **Task code:** SCRUM-495 (Hiếu Vũ Đức)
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
| TC-01 | Mở D6-11 bằng PLATFORM_ADMIN | Mở /#/platform/saas-metrics | Thẻ MRR, cơ sở mới, tỷ lệ rời bỏ, ARPU; theo gói, theo kênh; chi tiết theo tháng | Đúng (MRR 0 vì CSDL chưa có thanh toán PAID) | **PASS** | evidence/TC-01_PASS_tong-quan.jpg | — |
| TC-02 | Gán kênh bán cho cơ sở thử | Đổi "QA Chi nhanh 1" sang Online | Thông báo, bảng tách dòng Online | "Đã gán Online cho QA Chi nhanh 1.", bảng có dòng 12/2026 Online | **PASS** | evidence/TC-02_PASS_gan-kenh-online.jpg | — |
| TC-03 | Nhãn gói / kênh trên thẻ | Xem thẻ Theo gói / Theo kênh bán | Nhãn tiếng Việt | Hiện mã thô CHUA_CO_GOI, DIRECT, ONLINE | **FAIL** | evidence/TC-03_FAIL_nhan-ma-tho.jpg | SCRUM-626 |
| TC-04 | Nhật ký thao tác khi gán kênh | Đối chiếu audit_logs sau TC-02 | before DIRECT, after ONLINE | before ONLINE, after ONLINE | **FAIL** | evidence/TC-04_FAIL_audit-before-sai.txt | SCRUM-626 |
| TC-05 | Tài khoản không phải PLATFORM_ADMIN | Gọi bằng tài khoản Quản lý chi nhánh | 403 | 403 PLATFORM_ADMIN_REQUIRED | **PASS** | ../SCRUM-539/evidence/AUTO_playwright_co-token-lan1.txt | — |
| TC-06 | Đổi số tháng hiển thị | months 1 / 12 / 24 | Kẹp 3–12 | 3 / 12 / 12 | **PASS** | ../SCRUM-537/evidence/WB_api_saas.txt | — |
| TC-07 | MRR thuê bao năm ở các tháng sau | Không có dữ liệu thanh toán PAID trên CSDL nhóm → kiểm bằng dữ liệu giả lập | MRR đều mỗi tháng | Chỉ tháng trả tiền có MRR | **FAIL** | ../SCRUM-537/evidence/WB_probe_saas_metrics.txt | SCRUM-625 |
