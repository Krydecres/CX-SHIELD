# Test Cases — SCRUM-332: [E18.2] Kiểm thử mã nguồn quy trình xử lý sự cố và phân công

- **Story:** SCRUM-165 [E18.2] Quy trình xử lý sự cố đa tầng, phân công & nhật ký — D4-05
- **Task code:** SCRUM-266 (Long Quốc Cường)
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
| TC-01 | Mã nguồn | Unit test chạy qua | `./mvnw test` | Failures 0 | ComplaintServiceTest 8/8 (phân công, đóng cần ghi chú, thông báo, leo thang, nhật ký, quá hạn) | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-02 | Mã nguồn | Chỉ phân công cho nhân sự hợp lệ | Đọc validateAssignee | ACTIVE, chưa xoá, thuộc chi nhánh hoặc OWNER | Đúng; sai → 422 INVALID_ASSIGNEE | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-03 | Mã nguồn | Bước quản lý duyệt phương án (ACT-04) | Đọc ComplaintService, DTO, màn D4-05 | Có đề xuất → duyệt → đóng | Không có bước duyệt; ai có quyền cập nhật cũng đóng được | **FAIL** | evidence/unit-tests-va-rls.txt | SCRUM-606 |
| TC-04 | Mã nguồn | Đóng phải có ghi chú, ghi chú ≤ 2000 | Đọc updateTicket | 422 NOTE_REQUIRED / NOTE_TOO_LONG | Đúng | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-05 | Mã nguồn | Leo thang | Đọc escalate | Tăng mức ưu tiên, NEW → IN_PROGRESS, ghi nhật ký, báo người phụ trách | Đúng; ghi chú: vẫn leo thang được khiếu nại đã giải quyết/đóng | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-06 | Mã nguồn | Lỗi gửi thông báo không làm hỏng thao tác chính | Đọc notifyAssignee | Bắt lỗi, chỉ ghi log | try/catch RuntimeException | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-07 | Mã nguồn | Nội dung nhật ký | Đọc chuỗi action | Tiếng Việt, tên người | "Ticket updated: …", "Escalated by <uuid>" | **FAIL** | evidence/unit-tests-va-rls.txt | SCRUM-608 |
