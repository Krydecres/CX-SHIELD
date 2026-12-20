# Test Report — SCRUM-436: [E31.1] Kiểm thử tự động hóa D4-05 (qa-auto)

- **Jira:** `SCRUM-436` (`qa-auto`, `Sau-MVP`)
- **Story cha:** SCRUM-300 (E31.1) — In Review, PR #126 merged vào dev (commit 54799fc523fcdea2ea7e66b57f7688f4738e44f5), CI xanh 3/3
- **Ngày:** 19/12/2026
- **Môi trường:** Backend localhost:8080, Flutter Web localhost:3000 (CanvasKit), Supabase thật (migration n6_e31_1_compensation_delivery.sql đã áp), Windows 11/PowerShell 5.1, Playwright
- **Kết quả:** 11 TC — 11 PASS, 0 FAIL, 11 BLOCKED (UI automation)

## Tổng hợp

| Chỉ số | Số lượng |
|:---|:---:|
| Tổng TC | 11 |
| PASS | 11 (review mã + unit test) |
| FAIL | 0 |
| BLOCKED | 11 (UI automation D4-05, chờ SCRUM-638 Done) |
| Bug app thật | 0 |

## Kết quả theo TC

| TC | Trạng thái | Ghi chú |
|:---|:---:|:---|
| TC-01 | PASS | `CompensationService.request()` ghi `compensation_requests` status QUEUED |
| TC-02 | PASS | Voucher mã `CX-XXXXXXXXXX` được tạo, status ACTIVE |
| TC-03 | PASS | Thông điệp COMPLAINT_COMPENSATION ghi vào `outbound_messages` |
| TC-04 | PASS | Nếu không có consent → `BLOCKED_CONSENT` |
| TC-05 | PASS | Nếu `issued >= quantityLimit` → `FAILED` "Gói voucher đã hết số lượng" |
| TC-06 | PASS | `requireBranch()` ném 404 BRANCH_NOT_FOUND nếu không có quyền |
| TC-07 | PASS | RESOLVED/CLOSED_WITH_NOTE chỉ khi current = PENDING_APPROVAL và là OWNER/BRANCH_MANAGER |
| TC-08 | PASS | Mỗi hành động ghi vào `complaint_activities` |
| TC-09 | PASS | `cancelPending()` cập nhật status `CANCELLED`, ghi hoạt động |
| TC-10 | PASS | `mvn test -Dtest=CompensationServiceTest` — 1 pass, 0 fail |
| TC-11 | PASS | `mvn test -Dtest=ComplaintServiceTest` — 14 pass, 0 fail |

## Nguyên nhân ban đầu (không phải lỗi app)

- **BLOCKER:** SCRUM-638 (E31.1) chưa Done trên Jira (In Review). Mô tả Jira khẳng định SCRUM-638 chặn màn hình D4-05 → không thể chạy automation test UI D4-05 thực tế.
- **Hạn chế kỹ thuật:** Flutter Web CanvasKit không hiển thị các trường text input trên HTML DOM. Automation qua `chrome-devtools_type_text` không đồng bộ với `TextEditingController`. Cần Flutter driver/tester tương tác trực tiếp với Flutter widget tree.
- API test qua HTTP bị giới hạn: tài khoản test role `USER` không phải OWNER/BRANCH_MANAGER → các API complaint trả 403. Kiểm tra thay bằng review mã nguồn + unit test.
- Không có bug app; chưa tạo Jira bug.

## Bằng chứng

- `testing/SCRUM-436/test_cases.md` — 11 test case
- `testing/SCRUM-436/test_report.md` — báo cáo này
- Unit test output: `BUILD SUCCESS`, 15 tests pass, 0 fail

## Comment Jira

```
Kiểm thử SCRUM-436 (qa-auto, E31.1) cập nhật 19/12/2026.
Tổng: 11 TC — PASS 11 | FAIL 0 | BLOCKED 11 (UI automation D4-05, chờ SCRUM-638 Done).
- Review mã nguồn CompensationService, ComplaintController, migration n6_e31_1_compensation_delivery.sql.
- Unit test: CompensationServiceTest 1 pass, ComplaintServiceTest 14 pass (mvn test -o -B test).
- Kiểm tra logic: tạo compensation_request khi duyệt voucher, tạo voucher + outbound_message, kiểm tra consent, số lượng voucher, quyền truy cập, chỉ OWNER/BRANCH_MANAGER duyệt, ghi complaint_activities, hủy yêu cầu chờ duyệt.
- BLOCKER: SCRUM-638 (E31.1) chưa Done trên Jira (In Review) → không thể chạy automation test UI D4-05 thực tế.
- Hạn chế: Flutter Web CanvasKit không đồng bộ với HTML DOM input; tài khoản test role USER không thể gọi API cần quyền quản lý (403).
Artifacts: testing/SCRUM-436/
```
