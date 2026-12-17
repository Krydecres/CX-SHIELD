# Test Cases — SCRUM-351: [E7.2] Kiểm thử chức năng quản lý chi nhánh

- **Story:** SCRUM-141 [E7.2] Quản lý Danh mục Chi nhánh & Cơ sở Kinh doanh Tập trung — màn D3-03
- **Task code:** SCRUM-272 (Dang Ngoc Chau)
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
| TC-01 | Mở D3-03 xem danh sách chi nhánh | 1. Đăng nhập Chủ cơ sở thử<br>2. Mở /#/branches | Hiện CN01, tổng số, trạng thái | Đúng như mong đợi | **PASS** | evidence/TC-01_PASS_danh-sach.jpg | — |
| TC-02 | Thêm chi nhánh với dữ liệu sai (luồng sai) | 1. Mã "C", tên trống, hotline "123"<br>2. Tạo | Báo lỗi từng ô, không lưu | 3 lỗi tiếng Việt đúng ô | **PASS** | evidence/TC-02_PASS_du-lieu-sai.jpg | — |
| TC-03 | Thêm chi nhánh trùng mã (luồng sai) | 1. Mã "cn01"<br>2. Tạo | Báo mã "CN01" đã tồn tại | "Mã chi nhánh "CN01" đã tồn tại trong cơ sở." | **PASS** | evidence/TC-03_PASS_trung-ma.jpg | — |
| TC-04 | Thêm chi nhánh hợp lệ | 1. CN02, tên, địa chỉ, hotline 0901234567<br>2. Tạo | Thông báo thành công, có thẻ CN02 | Đúng; tổng số chi nhánh: 2 | **PASS** | evidence/TC-04_PASS_them-chi-nhanh.jpg | — |
| TC-05 | Chi nhánh mới hiện trong ô chọn chi nhánh ở thanh trên cùng | Mở ô chọn chi nhánh | Có CN01 và CN02 | Đúng | **PASS** | evidence/TC-05_PASS_o-chon-chi-nhanh.jpg | — |
| TC-06 | Chỉnh sửa tên và trạng thái chi nhánh | 1. Chỉnh sửa CN02: tên "- Q3", trạng thái Tạm ngưng<br>2. Lưu | Cập nhật thẻ, "Đang hoạt động: 1" | Đúng như mong đợi | **PASS** | evidence/TC-06_PASS_chinh-sua.jpg | — |
