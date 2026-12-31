# Test Cases — SCRUM-435: [E31.1] Kiểm thử tạo voucher đền bù (D4-05, qa-bb)

- **Jira:** `SCRUM-435` (`qa-bb`, `Sau-MVP`)
- **Story cha:** SCRUM-300 (E31.1) — In Review, PR #126 merged vào dev (commit 54799fc), CI xanh 3/3
- **Màn hình:** D4-05 — Đơn đền bù / compensation
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Môi trường:** Backend localhost:8080, Flutter Web localhost:3000, Supabase thật (migration n6_e31_1_compensation_delivery.sql đã áp), Windows 11/PowerShell 5.1
- **Tài khoản QA:** `longcuongctb@gmail.com` / `admin1` (vai trò USER)
- **Trạng thái:** **BLOCKED** — chờ SCRUM-638 (E31.1) chuyển sang Done trên Jira (hiện đang In Review)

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
| TC-09 | Kiểm tra migration compensation_settings | Có bảng `compensation_settings` | Đọc migration `n6_e31_1_compensation_delivery.sql` | Bảng có cột business_id, enabled, default_reward_id, preferred_channel, fallback_to_sms |
| TC-10 | Kiểm tra migration compensation_requests | Có bảng `compensation_requests` | Đọc migration `n6_e31_1_compensation_delivery.sql` | Bảng có cột feedback_id, ticket_id, business_id, reward_id, voucher_id, customer_id, outbound_message_id, status, channel, error_message |
| TC-11 | Unit test CompensationService | `mvn test -Dtest=CompensationServiceTest` | Chạy Maven | 1 test pass, 0 fail |
| TC-12 | Unit test ComplaintService | `mvn test -Dtest=ComplaintServiceTest` | Chạy Maven | 14 test pass, 0 fail |

**BLOCKER:** SCRUM-638 (E31.1) chưa chuyển sang Done trên Jira (hiện In Review). Mô tả Jira của SCRUM-638 khẳng định nó chặn màn hình D4-05 và theo dõi khiếu nại → SCRUM-435 không thể kiểm thử thực tế trên UI D4-05. Kiểm tra thay bằng review mã nguồn + unit test (giống SCRUM-434).
