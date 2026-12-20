# Test Cases — SCRUM-434: [E31.1] Kiểm thử mã nguồn tự động gửi voucher đền bù

- **Jira:** `SCRUM-434` (`qa-wb`, `Sau-MVP`)
- **Story cha:** SCRUM-300 (E31.1) — In Review, PR #126 merged vào dev (commit 54799fc), CI xanh 3/3
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Môi trường:** Backend localhost:8080, Supabase thật, Windows 11/PowerShell 5.1

| TC | Tiêu chí | Precondition | Cách kiểm tra | Kết quả mong đợi |
|:---|:---|:---|:---|:---|
| TC-01 | Logic tạo compensation_request khi duyệt voucher | `COMPENSATION_SERVICE` đã inject | Đọc `CompensationService.request()` | Ghi dòng vào `compensation_requests` với status `QUEUED`, `approved_by` = actor |
| TC-02 | Logic tạo voucher và outbound_message | Có `compensation_requests`, `vouchers`, `outbound_messages` bảng | Đọc mã tạo `vouchers` + `outbound_messages` | Tạo voucher mã `CX-XXXXXXXXXX`, ghi vào `outbound_messages` với channel từ `compensation_settings` |
| TC-03 | Kiểm tra consent trước khi gửi | Có `feedbacks` + `customers` bảng | Đọc kiểm tra `consent_at` | Nếu không có consent → đánh dấu `BLOCKED_CONSENT`, không tạo outbound_message |
| TC-04 | Kiểm tra số lượng voucher | Có `rewards` với `quantity_limit` | Đọc kiểm tra `issued >= quantityLimit` | Nếu hết → đánh dấu `FAILED` "Gói voucher đã hết số lượng" |
| TC-05 | Kiểm tra truy cập theo cơ sở/chi nhánh | `accountRepository.findBranch(token, branchId)` | Đọc `requireBranch()` | Nếu không tìm thấy branch hoặc không có quyền → ném 404 BRANCH_NOT_FOUND |
| TC-06 | Kiểm tra chỉ OWNER/BRANCH_MANAGER duyệt hoàn tất | `MANAGER_ROLES = [OWNER, BRANCH_MANAGER]` | Đọc `enforceApprovalFlow()` | RESOLVED/CLOSED_WITH_NOTE chỉ được khi current = PENDING_APPROVAL và là manager |
| TC-07 | Kiểm tra ghi complaint_activities | Có `complaint_activities` bảng | Đọc `activity()` | Mỗi hành động (REQUESTED, APPROVED, QUEUED, BLOCKED, CANCELLED) ghi dòng vào complaint_activities |
| TC-08 | Kiểm tra unit test CompensationService | `mvn test -Dtest=CompensationServiceTest` | Chạy Maven | 1 test pass, 0 fail |
| TC-09 | Kiểm tra unit test ComplaintService | `mvn test -Dtest=ComplaintServiceTest` | Chạy Maven | 14 test pass, 0 fail |
| TC-10 | Kiểm tra xử lý lỗi đầu vào | `UpdateComplaintTicketRequest` | Đọc `normalize()`, `ticketStatus()` | Status/priority không hợp lệ → 422; note quá 2000 ký tự → 422 |

Ghi chú: API test qua HTTP bị giới hạn do tài khoản test có role `USER`, không phải OWNER/BRANCH_MANAGIER — không thể gọi `GET /branches/{branchId}/complaints` (bị 403). Kiểm tra chủ yếu qua review mã nguồn + unit test.
