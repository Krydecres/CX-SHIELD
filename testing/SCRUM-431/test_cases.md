# Test Cases — SCRUM-431: [E22.2] Kiểm thử mã nguồn theo dõi tiến độ khiếu nại

- **Jira:** `SCRUM-431` (`qa-wb`, `Sau-MVP`)
- **Story cha:** SCRUM-299 (E22.2) — In Review, PR #127 merged vào dev (commit 54799fc), CI xanh 3/3
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Môi trường:** Backend localhost:8080, Supabase thật, Windows 11/PowerShell 5.1, Maven

| TC | Tiêu chí | Precondition | Cách kiểm tra | Kết quả mong đợi |
|:---|:---|:---|:---|:---|
| TC-01 | Truy vấn khiếu nại theo chi nhánh | `accountRepository.findBranch(token, branchId)` | Đọc `ComplaintRepository.findByBranch()` | Chỉ lấy feedbacks 1–3 sao của branch, join survey_responses/survey_sessions, limit 100 |
| TC-02 | Chi tiết khiếu nại | `feedbackId` thuộc branch | Đọc `ComplaintRepository.findById()` | Trả 1 dòng kèm survey_responses (star_rating, rated_at, table_or_area_code) |
| TC-03 | Truy vấn incident_tickets | `feedbackIds` không rỗng | Đọc `ComplaintRepository.findTickets()` | Join vouchers + compensation_requests, trả compensation_voucher_code/delivery_status/error |
| TC-04 | Tạo ticket mới | Giá trị `values` đầy đủ | Đọc `ComplaintRepository.insertTicket()` | INSERT vào incident_tickets, trả về row tạo mới |
| TC-05 | Cập nhật ticket | `ticketId` tồn tại | Đọc `ComplaintRepository.updateTicket()` | UPDATE incident_tickets theo id, trả về row đã sửa |
| TC-06 | Ghi ticket_logs | `ticketId` + hành động | Đọc `ComplaintRepository.insertLog()` | INSERT vào ticket_logs với user_id, action, created_at |
| TC-07 | Đọc ticket_logs theo thời gian | `ticketId` | Đọc `ComplaintRepository.findLogs()` | ORDER BY created_at asc, id asc, join users để lấy actor_name |
| TC-08 | Đọc complaint_activities | `feedbackId` | Đọc `ComplaintRepository.findActivities()` | Dùng session service_role, join users, ORDER BY created_at asc |
| TC-09 | Cập nhật voice record | `businessId`, `branchId`, `feedbackId` | Đọc `ComplaintRepository.updateFeedbackVoice()` | UPDATE feedbacks với id + business_id + branch_id (phạm vi chi nhánh) |
| TC-10 | Ghi notification | `business_id`, `branch_id`, `user_id` | Đọc `ComplaintRepository.insertNotification()` | INSERT vào notifications bằng session service_role |
| TC-11 | Ghi complaint_messages | `feedback_id`, `message_type`, `body` | Đọc `ComplaintRepository.insertCustomerMessage()` | INSERT vào complaint_messages |
| TC-12 | Public tracking load | Token hợp lệ (JWT ký bởi ComplaintTrackingTokenService) | Đọc `ComplaintTrackingService.load()` | Verify token → truy vấn feedbacks + incident_tickets + complaint_messages → TrackingResponse |
| TC-13 | Mapping status tiến độ | `ticket_status` | Đọc `ComplaintTrackingService.statusKey()` | NEW→Đang xác minh, IN_PROGRESS/PENDING_APPROVAL→Đang xử lý, RESOLVED/CLOSED→Đã xử lý |
| TC-14 | Các bước tiến độ | `current` status | Đọc `ComplaintTrackingService.steps()` | RECEIVED (luôn complete), IN_PROGRESS (active>=1), RESOLVED (active>=2) |
| TC-15 | Chỉ OWNER/BRANCH_MANAGER cập nhật | `MANAGER_ROLES = [OWNER, BRANCH_MANAGER]` | Đọc `ComplaintService.isManager()` + `enforceApprovalFlow()` | RESOLVED/CLOSED_WITH_NOTE chỉ khi manager và current = PENDING_APPROVAL |
| TC-16 | Unit test ComplaintService | `mvn test -Dtest=ComplaintServiceTest` | Chạy Maven | 14 test pass, 0 fail |
| TC-17 | Unit test ComplaintTrackingTokenService | `mvn test -Dtest=ComplaintTrackingTokenServiceTest` | Chạy Maven | Test pass, 0 fail |
| TC-18 | Unit test ComplaintVoiceService | `mvn test -Dtest=ComplaintVoiceServiceTest` | Chạy Maven | 7 test pass, 0 fail |

Ghi chú: API test qua HTTP bị giới hạn do tài khoản test role `USER`, không phải OWNER/BRANCH_MANAGER. Kiểm tra chủ yếu qua review mã nguồn + unit test.
