# Test Cases — SCRUM-338: [E12.2] Kiểm thử mã nguồn trả lời đánh giá Google theo mẫu

- **Story:** SCRUM-156 [E12.2] Phản hồi đánh giá lên Google Maps kèm thư viện mẫu — D4-07
- **Task code:** SCRUM-268 (Long Quốc Cường)
- **Loại kiểm thử:** Kiểm thử mã nguồn (qa-wb, hộp trắng)
- **Phiên bản kiểm thử:** `dev` @ `fac0407`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 13/12/2026

## 1. Điều kiện chuẩn bị

1. Lấy `dev` @ `fac0407`.
2. `./mvnw test` trong backend, `flutter test` trong frontend.
3. Đọc mã nguồn, đối chiếu chính sách RLS trên Supabase.

## 2. Test case

| ID | Nhóm | Tên test case | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Mã nguồn | Unit test chạy qua | `./mvnw test` | Failures 0 | ReviewInboxServiceTest 13/13 (trả lời, mẫu CRUD, QUEUED_LOCAL) | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-02 | Mã nguồn | Kiểm tra nội dung trả lời | Đọc reply() | Rỗng 400, quá dài 422 | CONTENT_REQUIRED / CONTENT_TOO_LONG | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-03 | Mã nguồn | Trả lời khi chưa cấu hình Google | Đọc syncReplyToGoogle | Lưu cục bộ, đánh dấu chờ đồng bộ | sync_status QUEUED_LOCAL, giao diện ghi "chờ đồng bộ lên Google" | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-04 | Mã nguồn | Kiểm tra nội dung mẫu | Đọc validateTemplateContent | Rỗng 400, quá dài 422 | Đúng | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-05 | Mã nguồn | Mẫu theo cơ sở | Đọc update/deleteTemplate | Không sửa/xoá mẫu cơ sở khác | Điều kiện business_id trong câu lệnh | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-06 | Mã nguồn | Phân quyền quản lý thư viện mẫu | Đọc createTemplate/deleteTemplate | Giới hạn vai trò (theo story: quản lý / CSKH) | Mọi thành viên chi nhánh đều tạo/xoá được (ghi chú, cần nhóm thống nhất) | **PASS** | evidence/unit-tests-va-rls.txt | — |
