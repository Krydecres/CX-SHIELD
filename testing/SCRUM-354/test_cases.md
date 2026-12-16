# Test Cases — SCRUM-354: [E7.3] Kiểm thử chức năng phân quyền vai trò và nhân sự (RBAC)

- **Story:** SCRUM-142 [E7.3] Phân quyền Vai trò Người dùng & Quản lý Phân bổ Nhân sự (RBAC) — màn D3-04
- **Task code:** SCRUM-273 (Dang Ngoc Chau)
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
| TC-01 | Mở D3-04: danh sách nhân sự và ma trận 6 vai trò | Mở /#/staff bằng Chủ cơ sở thử | Thấy Chủ cơ sở + ma trận quyền chỉ xem | Đúng như mong đợi | **PASS** | evidence/TC-01_PASS_danh-sach-ma-tran.jpg | — |
| TC-02 | Mời email chưa có tài khoản | 1. Thêm nhân sự<br>2. Email chưa đăng ký, vai trò Quản lý, CN01 | Gửi được lời mời qua email | "Không tìm thấy tài khoản đã đăng ký với email này."; không có luồng mời | **FAIL** | evidence/TC-02_email-chua-dang-ky.jpg | SCRUM-624 |
| TC-03 | Thêm Quản lý chi nhánh CN01 (email viết hoa) | Email QA.CX.BM.1612@example.test, mã NV QL01, CN01 | Thêm thành công, hiện vai trò + chi nhánh | Đúng; email chuẩn hoá chữ thường | **PASS** | evidence/TC-03_PASS_them-quan-ly.jpg | — |
| TC-04 | Thêm Thu ngân nhưng chưa chọn chi nhánh (luồng sai) | Vai trò Thu ngân, không chọn chi nhánh | Báo lỗi | "Vui lòng chọn ít nhất một chi nhánh phụ trách." | **PASS** | evidence/TC-04_PASS_thieu-chi-nhanh.jpg | — |
| TC-05 | Thêm Thu ngân CN02 | Chọn CN02 → Thêm | Thêm thành công | Đúng. Ghi chú: phụ đề "…của QA Chi nhanh 1" nhưng danh sách gồm cả nhân sự CN02 | **PASS** | evidence/TC-05_PASS_them-thu-ngan.jpg | SCRUM-624 (ghi chú) |
| TC-06 | Đăng nhập tài khoản được mời: chỉ thấy đúng chi nhánh, đúng quyền | 1. Đăng nhập Quản lý CN01 trên web<br>2. Gọi API bằng token Quản lý / Thu ngân | Quản lý chỉ thấy CN01, không thêm chi nhánh / nhân sự; Thu ngân bị chặn sửa | Web: chỉ CN01, không có nút Thêm chi nhánh. API: Quản lý sửa CN01 200, CN02 404, thêm chi nhánh 403, thêm nhân sự 403; Thu ngân sửa chi nhánh / xem nhật ký / cài đặt đều 403 | **PASS** | evidence/TC-06_PASS_quan-ly-chi-thay-CN01.jpg, evidence/TC-06_api_phan-quyen.txt | — |
| TC-07 | Ngừng kích hoạt nhân sự | Chủ cơ sở đặt Thu ngân INACTIVE, Thu ngân gọi lại API | Thu ngân mất quyền | 404 BUSINESS_NOT_FOUND | **PASS** | ../SCRUM-353/evidence/WB_api_cap-nhat-nhan-su.txt | — |
