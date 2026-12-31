# Test Report — SCRUM-434: [E31.1] Kiểm thử mã nguồn tự động gửi voucher đền bù

- **Jira:** `SCRUM-434` (`qa-wb`, `Sau-MVP`)
- **Story cha:** SCRUM-300 (E31.1) — In Review, PR #126 merged vào dev (commit 54799fc523fcdea2ea7e66b57f7688f4738e44f5), CI xanh 3/3
- **Ngày:** 19/12/2026
- **Môi trường:** Backend localhost:8080, Supabase thật (migration n6_e31_1_compensation_delivery.sql đã áp), Windows 11/PowerShell 5.1, Maven
- **Kết quả:** 10 TC — 10 PASS, 0 FAIL, 0 BLOCKED

## Tổng hợp

| Chỉ số | Số lượng |
|:---|:---:|
| Tổng TC | 10 |
| PASS | 10 |
| FAIL | 0 |
| BLOCKED | 0 |
| Bug app thật | 0 |

## Kết quả theo TC

| TC | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 | PASS | `CompensationService.request()` ghi `compensation_requests` status QUEUED, `approved_by` = actor |
| TC-02 | PASS | Tạo voucher mã `CX-XXXXXXXXXX`, ghi `outbound_messages` với channel từ `compensation_settings` |
| TC-03 | PASS | Nếu không có consent → `BLOCKED_CONSENT`, không tạo outbound_message |
| TC-04 | PASS | Nếu `issued >= quantityLimit` → `FAILED` "Gói voucher đã hết số lượng" |
| TC-05 | PASS | `requireBranch()` ném 404 BRANCH_NOT_FOUND nếu không tìm thấy branch/không có quyền |
| TC-06 | PASS | RESOLVED/CLOSED_WITH_NOTE chỉ khi current = PENDING_APPROVAL và là OWNER/BRANCH_MANAGER |
| TC-07 | PASS | Mỗi hành động (REQUESTED, APPROVED, QUEUED, BLOCKED, CANCELLED) ghi dòng vào `complaint_activities` |
| TC-08 | PASS | `mvn test -Dtest=CompensationServiceTest` — 1 pass, 0 fail |
| TC-09 | PASS | `mvn test -Dtest=ComplaintServiceTest` — 14 pass, 0 fail |
| TC-10 | PASS | Status/priority không hợp lệ → 422; note quá 2000 ký tự → 422 |

## Nguyên nhân ban đầu (không phải lỗi app)

- API test qua HTTP bị giới hạn: tài khoản test role `USER` không phải OWNER/BRANCH_MANAGER → `GET /branches/{branchId}/complaints` trả 403. Kiểm tra thay vào đó qua review mã nguồn + unit test.
- Không có bug app; chưa tạo Jira bug.

## Bằng chứng

- `testing/SCRUM-434/test_cases.md` — 10 test case
- `testing/SCRUM-434/test_report.md` — báo cáo này
- Unit test output: `BUILD SUCCESS`, 15 tests pass, 0 fail

## Comment Jira

```
Kiểm thử SCRUM-434 (qa-wb, E31.1) cập nhật 19/12/2026.
Tổng: 10 TC — PASS 10 | FAIL 0 | Bug app thật: 0.
- Review mã nguồn CompensationService, ComplaintController, ComplaintTrackingController.
- Unit test: CompensationServiceTest 1 pass, ComplaintServiceTest 14 pass (mvn test -o -B test).
- Kiểm tra logic: tạo compensation_request, voucher, outbound_message; kiểm tra consent, số lượng voucher, quyền truy cập theo cơ sở/chi nhánh, chỉ OWNER/BRANCH_MANAGER duyệt hoàn tất, ghi complaint_activities.
- Giới hạn: tài khoản test role USER không thể gọi API GET complaints (403, cần OWNER/BRANCH_MANAGER); kiểm tra thay bằng review mã + unit test.
Artifacts: testing/SCRUM-434/
```
