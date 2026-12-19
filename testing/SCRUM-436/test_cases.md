# Test Cases — SCRUM-436: [E31.1] Kiểm thử tự động hóa D4-05 (qa-auto)

- **Jira:** `SCRUM-436` (`qa-auto`, `Sau-MVP`)
- **Story cha:** SCRUM-300 (E31.1) — In Review, PR #126 merged vào dev (commit 54799fc), CI xanh 3/3
- **Màn hình:** D4-05 — Đơn đền bù / compensation (tự động hóa)
- **Branch:** `eb66fee8-f5fe-4c94-b0dd-931a05da6ba8`
- **Môi trường:** Backend localhost:8080, Flutter Web localhost:3000 (CanvasKit), Supabase thật, Windows 11/PowerShell 5.1, Playwright
- **Tài khoản QA:** `longcuongctb@gmail.com` / `admin1` (vai trò USER)
- **Trạng thái:** **BLOCKED** — chờ SCRUM-638 (E31.1) chuyển sang Done trên Jira (hiện đang In Review)

| TC | Tiêu chí | Precondition | Cách kiểm tra | Kết quả mong đợi |
|:---|:---|:---|:---|:---|
| TC-01 | Tự động tạo compensation_request khi duyệt voucher | `COMPENSATION_SERVICE` đã inject | Đọc `CompensationService.request(...)` | Ghi dòng vào `compensation_requests` status QUEUED |
| TC-02 | Tự động tạo voucher mã | Có `rewards`, `vouchers` bảng | Đọc tạo voucher trong `request()` | Voucher mã `CX-XXXXXXXXXX` được tạo, status ACTIVE |
| TC-03 | Tự động gửi outbound_message | Có `outbound_messages` bảng | Đọc tạo message trong `request()` | Thông điệp COMPLAINT_COMPENSATION được ghi vào outbound_messages |
| TC-04 | Kiểm tra consent tự động | Có `feedbacks`, `customers` bảng | Đọc kiểm tra consent trong `request()` | Nếu không có consent → BLOCKED_CONSENT |
| TC-05 | Kiểm tra số lượng voucher tự động | Có `rewards` quantity_limit | Đọc kiểm tra issued >= quantityLimit | Nếu hết → FAILED "Gói voucher đã hết số lượng" |
| TC-06 | Kiểm tra quyền truy cập tự động | `accountRepository.findBranch` | Đọc `requireBranch()` | 404 BRANCH_NOT_FOUND nếu không có quyền |
| TC-07 | Chỉ OWNER/BRANCH_MANAGER duyệt | `MANAGER_ROLES = [OWNER, BRANCH_MANAGER]` | Đọc `enforceApprovalFlow()` | RESOLVED/CLOSED_WITH_NOTE chỉ khi manager |
| TC-08 | Ghi complaint_activities tự động | Có `complaint_activities` bảng | Đọc `activity()` | Mỗi hành động ghi vào complaint_activities |
| TC-09 | Hủy yêu cầu chờ duyệt tự động | Có `compensation_requests` PENDING_APPROVAL | Đọc `cancelPending()` | Status CANCELLED, ghi hoạt động |
| TC-10 | Unit test CompensationService | `mvn test -Dtest=CompensationServiceTest` | Chạy Maven | 1 test pass, 0 fail |
| TC-11 | Unit test ComplaintService | `mvn test -Dtest=ComplaintServiceTest` | Chạy Maven | 14 test pass, 0 fail |

**BLOCKER:** SCRUM-638 (E31.1) chưa chuyển sang Done trên Jira (hiện In Review). Mô tả Jira của SCRUM-638 khẳng định nó chặn màn hình D4-05 và theo dõi khiếu nại → SCRUM-436 không thể chạy automation test trên UI D4-05 thực tế. Kiểm tra thay bằng review mã nguồn + unit test.

**Ghi hạn chế kỹ thuật:** Flutter Web CanvasKit không hiển thị các trường text input trên HTML DOM. Việc tương tác UI qua `chrome-devtools_type_text` không đồng bộ với `TextEditingController` của Flutter. Automation test trên D4-05 cần Flutter driver/tester có khả năng tương tác trực tiếp với Flutter widget tree.
