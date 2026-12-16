# Test Cases — SCRUM-357: [E24.1] Kiểm thử chức năng nhật ký thao tác hệ thống

- **Story:** SCRUM-178 [E24.1] Nhật ký Thao tác & Kiểm toán Hệ thống — màn D5-14
- **Task code:** SCRUM-274 (Dang Ngoc Chau)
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
| TC-01 | Chủ cơ sở xem nhật ký trên D5-14 | 1. Thực hiện tạo/sửa chi nhánh, thêm nhân sự<br>2. Mở /#/audit-logs | Thấy các thao tác vừa làm | Lần 1: trống (SCRUM-617). Kiểm lại sau migration: hiện đủ thao tác, đúng người, thời gian (loại SALES_CHANNEL còn hiện mã thô) | **PASS** | evidence/TC-01_FAIL_nhat-ky-trong.jpg, evidence/TC-01_retest_PASS_chu-co-so-thay-nhat-ky.jpg | SCRUM-617 (Done) |
| TC-02 | Thao tác bằng 2 tài khoản khác nhau được ghi đúng người, đúng thời gian | OWNER tạo/sửa CN02 + thêm 2 nhân sự; Quản lý sửa CN01 → đối chiếu bảng audit_logs | 5 dòng, đúng vai trò, thời gian | 5 dòng: 4 OWNER, 1 BRANCH_MANAGER, thời gian khớp lúc thao tác (05:03–05:05 UTC) | **PASS** | — | — |
| TC-03 | Quản lý chi nhánh chỉ thấy nhật ký chi nhánh mình | Đăng nhập Quản lý CN01, mở D5-14 | Chỉ thấy dòng của CN01 | Kiểm lại sau migration: chỉ thấy 1 dòng UPDATE BRANCH của CN01 | **PASS** | evidence/TC-03_retest_PASS_quan-ly-chi-thay-CN01.jpg | — |
| TC-04 | Thu ngân không xem được nhật ký | Gọi API bằng token Thu ngân | 403 | 403 | **PASS** | ../SCRUM-354/evidence/TC-06_api_phan-quyen.txt | — |
| TC-05 | Xuất Excel | Bấm "Xuất Excel" / gọi /export | Tải được audit-logs.xlsx | 400 "Kích thước trang tối đa là 100." | **FAIL** | ../SCRUM-358/evidence/AUTO_playwright_co-token-lan1.txt | SCRUM-627 |
| TC-06 | Nhật ký sửa phản hồi, duyệt / đổi voucher | Đọc mã nguồn các luồng tương ứng | Có ghi nhật ký | Không có lời gọi ghi nhật ký | **FAIL** | — | SCRUM-618 |
