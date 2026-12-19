# Test Cases — SCRUM-429: [E22.1] Kiểm thử tạo voucher đền bù cho khách hàng (voucher wallet)

- **Jira:** `SCRUM-429` (`qa-bb`, `Sau-MVP`)
- **Story cha:** SCRUM-299 (E22.2) / SCRUM-300 (E31.1) — In Review, PR #127 merged vào dev (commit 54799fc), CI xanh 3/3
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Môi trường:** Backend localhost:8080, Supabase thật (migrations n6_e22_2_complaint_tracking.sql và n6_e31_1_compensation_delivery.sql đã áp), Windows 11/PowerShell 5.1, Maven
- **Tài khoản QA:** `longcuongctb@gmail.com` / `admin1` (vai trò USER, không phải OWNER/BRANCH_MANAGER)

| TC | Tiêu chí | Precondition | Cách kiểm tra | Kết quả mong đợi |
|:---|:---|:---|:---|:---|
| TC-01 | Tạo compensation_request khi duyệt voucher | `COMPENSATION_SERVICE` đã inject | Đọc `CompensationService.request(feedbackId, ticketId, businessId, rewardId, actorId, approved=true)` | Ghi dòng vào `compensation_requests` với status `QUEUED`, `approved_by` = actor |
| TC-02 | Tạo voucher và outbound_message | Có `compensation_requests`, `vouchers`, `outbound_messages` bảng | Đọc mã tạo `vouchers` + `outbound_messages` trong `request()` | Tạo voucher mã `CX-XXXXXXXXXX`, ghi vào `outbound_messages` với channel từ `compensation_settings` |
| TC-03 | Kiểm tra consent trước khi gửi | Có `feedbacks` + `customers` bảng | Đọc kiểm tra `consent_at` trong `request()` | Nếu không có consent → đánh dấu `BLOCKED_CONSENT`, không tạo outbound_message |
| TC-04 | Kiểm tra số lượng voucher | Có `rewards` với `quantity_limit` | Đọc kiểm tra `issued >= quantityLimit` trong `request()` | Nếu hết → đánh dấu `FAILED` "Gói voucher đã hết số lượng" |
| TC-05 | Kiểm tra truy cập theo cơ sở/chi nhánh | `accountRepository.findBranch(token, branchId)` | Đọc `requireBranch()` trong service | Nếu không tìm thấy branch hoặc không có quyền → ném 404 BRANCH_NOT_FOUND |
| TC-06 | Chỉ OWNER/BRANCH_MANAGER duyệt hoàn tất | `MANAGER_ROLES = [OWNER, BRANCH_MANAGER]` | Đọc `enforceApprovalFlow()` | RESOLVED/CLOSED_WITH_NOTE chỉ được khi current = PENDING_APPROVAL và là manager |
| TC-07 | Ghi complaint_activities | Có `complaint_activities` bảng | Đọc `activity()` trong `CompensationService` | Mỗi hành động (REQUESTED, APPROVED, QUEUED, BLOCKED, CANCELLED) ghi dòng vào complaint_activities |
| TC-08 | Hủy yêu cầu chờ duyệt | Có `compensation_requests` status `PENDING_APPROVAL` | Đọc `cancelPending()` | Cập nhật status thành `CANCELLED`, ghi hoạt động `COMPENSATION_CANCELLED` |
| TC-09 | Unit test CompensationService | `mvn test -Dtest=CompensationServiceTest` | Chạy Maven | 1 test pass, 0 fail |
| TC-10 | Unit test ComplaintService | `mvn test -Dtest=ComplaintServiceTest` | Chạy Maven | 14 test pass, 0 fail |

Ghi chú: API test qua HTTP bị giới hạn do tài khoản test role `USER`, không phải OWNER/BRANCH_MANAGER — không thể gọi các API cần quyền quản lý chi nhánh (403). Public API `/api/v1/public/customer-portal?token=` không yêu cầu xác thực nhưng cần token khách hàng hợp lệ từ `CustomerPortalTokenService.issue(customerId, businessId)`, token này chưa có sẵn cho tài khoản test. Kiểm tra chủ yếu qua review mã nguồn + unit test.
