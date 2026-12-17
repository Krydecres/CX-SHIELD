# Test Cases — SCRUM-350: [E7.2] Kiểm thử mã nguồn quản lý chi nhánh

- **Story:** SCRUM-141 [E7.2] Quản lý Danh mục Chi nhánh & Cơ sở Kinh doanh Tập trung — màn D3-03
- **Task code:** SCRUM-272 (Dang Ngoc Chau)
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
| WB-01 | Unit test backend và Flutter của E7.2 | `./mvnw test`, `flutter test` | Đạt hết | BranchControllerSecurityTest 7, BranchControllerTest 2, BranchServiceTest 10, SaveBranchRequestValidationTest 27; Flutter branches_page_test 12 — đạt (toàn bộ backend 937/937, Flutter 462/462) | **PASS** | evidence/WB_unit_tests.txt | — |
| WB-02 | Chỉ OWNER được thêm chi nhánh | Đọc `BranchService.createBranch` + RLS `branches_insert_owner`; gọi POST bằng token Quản lý | 403 | 403 "Chỉ Chủ cơ sở được thêm chi nhánh mới." | **PASS** | evidence/WB_api_phan-quyen-chi-nhanh.txt | — |
| WB-03 | Quản lý chỉ sửa chi nhánh được giao (RLS `has_branch_access`) | PUT CN01 và CN02 bằng token Quản lý CN01 | CN01 200, CN02 bị chặn | CN01 200; CN02 404 BRANCH_NOT_FOUND; GET chỉ trả CN01 | **PASS** | evidence/WB_api_phan-quyen-chi-nhanh.txt | — |
| WB-04 | Thu ngân không sửa được chi nhánh | PUT CN02 bằng token Thu ngân CN02 | 403 | 403 | **PASS** | evidence/WB_api_phan-quyen-chi-nhanh.txt | — |
| WB-05 | Kiểm tra dữ liệu đầu vào (mã 2–32 ký tự, tên ≤ 120, hotline, trạng thái) | Đọc `SaveBranchRequest`, test 27 ca; gửi mã "C", tên rỗng, hotline "123" | 400 kèm lỗi từng ô | 400, lỗi ở code / name / hotline | **PASS** | evidence/WB_unit_tests.txt | — |
| WB-06 | Trùng mã chi nhánh (khác hoa thường) | Tạo "cn01" khi đã có CN01 | 409 DUPLICATE_BRANCH_CODE, mã chuẩn hoá chữ hoa | Đúng như mong đợi | **PASS** | ../SCRUM-351/evidence/TC-03_PASS_trung-ma.jpg | — |
| WB-07 | Ghi audit_logs khi tạo / sửa chi nhánh | Tạo CN02, sửa CN02 (OWNER), sửa CN01 (Quản lý) → đối chiếu bảng audit_logs | Có dòng CREATE/UPDATE BRANCH đúng người, vai trò, branch_id | Có đủ 3 dòng, actor_role OWNER / BRANCH_MANAGER, branch_id đúng | **PASS** | — | — |
| WB-08 | Chưa đăng nhập / tài khoản ngoài cơ sở | Gọi API không token và bằng tài khoản không thuộc cơ sở | 401 / 404 | 401; 404 BUSINESS_NOT_FOUND | **PASS** | evidence/WB_api_ngoai-co-so.txt | — |
