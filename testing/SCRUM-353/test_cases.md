# Test Cases — SCRUM-353: [E7.3] Kiểm thử mã nguồn phân quyền vai trò và nhân sự (RBAC)

- **Story:** SCRUM-142 [E7.3] Phân quyền Vai trò Người dùng & Quản lý Phân bổ Nhân sự (RBAC) — màn D3-04
- **Task code:** SCRUM-273 (Dang Ngoc Chau)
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
| WB-01 | Unit test E7.3 | `./mvnw test`, `flutter test` | Đạt hết | StaffControllerSecurityTest 4, StaffServiceTest 21, Flutter staff_page_test 5 — đạt | **PASS** | evidence/WB_unit_tests.txt | — |
| WB-02 | Chỉ OWNER thêm / sửa nhân sự (service + RLS `memberships_manage_owner`) | POST staff bằng token Quản lý | 403 | 403 "Chỉ Chủ cơ sở được phép quản lý nhân sự…" | **PASS** | ../SCRUM-354/evidence/TC-06_api_phan-quyen.txt | — |
| WB-03 | Không hạ quyền / vô hiệu hoá Chủ cơ sở cuối cùng | PUT membership của chủ duy nhất: role CASHIER; status INACTIVE | 409 LAST_OWNER_REQUIRED | 409 cả hai ca | **PASS** | evidence/WB_api_cap-nhat-nhan-su.txt | — |
| WB-04 | Vai trò sai, chi nhánh thuộc cơ sở khác, thiếu chi nhánh | role ADMIN; branchIds chi nhánh cơ sở khác; branchIds rỗng | 400 INVALID_ROLE / INVALID_BRANCH / BRANCH_REQUIRED | Đúng như mong đợi | **PASS** | evidence/WB_api_cap-nhat-nhan-su.txt | — |
| WB-05 | Ngừng kích hoạt nhân sự mất quyền ngay, giữ lịch sử chi nhánh | PUT Thu ngân INACTIVE rồi gọi API bằng token Thu ngân | Bị chặn; branch_access giữ nguyên | 404 BUSINESS_NOT_FOUND; branchIds vẫn còn trong phản hồi | **PASS** | evidence/WB_api_cap-nhat-nhan-su.txt | — |
| WB-06 | Mời nhân sự bằng email | Đọc `StaffService.addStaff`; thêm email chưa đăng ký | Có cách mời người chưa có tài khoản (story "Mời nhân sự") | Chỉ thêm tài khoản đã đăng ký; email chưa đăng ký → 404 USER_NOT_FOUND, không gửi lời mời | **FAIL** | ../SCRUM-354/evidence/TC-02_email-chua-dang-ky.jpg | SCRUM-624 |
| WB-07 | Ghi audit_logs khi thêm / sửa nhân sự | Đối chiếu bảng audit_logs | Dòng CREATE/UPDATE MEMBERSHIP | Có 2 dòng CREATE MEMBERSHIP, actor_role OWNER | **PASS** | — | — |
