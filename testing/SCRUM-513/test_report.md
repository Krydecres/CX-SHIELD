# Test Report — SCRUM-513: [E33.3] Kiểm thử mã nguồn gửi và theo dõi yêu cầu hỗ trợ

- **Story cha:** SCRUM-471 (`[E33.3] Gửi Yêu cầu Hỗ trợ & Theo dõi Ticket có Cam kết Thời gian Phản hồi`)
- **Task code liên quan:** SCRUM-487 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** White-box (`qa-wb`)
- **Nhánh test:** `test/SCRUM-513-e33-3-support-tickets` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 10/12/2026

## 1. Tổng hợp kết quả
- **Tổng số test case:** 8
- **Pass:** 6
- **Fail:** 2 (`TC-WB-513-06`, `TC-WB-513-07`)
- **Blocked:** 0
- **Số Bug phát hiện:** 2 (`SCRUM-595`, `SCRUM-596`)

## 2. Kết quả chạy lệnh thực tế
1. **Backend JUnit (`Scrum513SupportTicketWhiteBoxTest` + `SupportTicketServiceTest`)**:
   - Lệnh: `.\mvnw.cmd test "-Dtest=Scrum513SupportTicketWhiteBoxTest,SupportTicketServiceTest"`
   - Kết quả: **11/11 PASS (`BUILD SUCCESS`)** (`SupportTicketServiceTest` 4/4, `Scrum513SupportTicketWhiteBoxTest` 7/7 — trong đó `tc06` & `tc07` chứng minh tái hiện lỗi).
   - Log: `testing/SCRUM-513/evidence/maven_test_513.log`
2. **Frontend Flutter Unit Test (`scrum_513_support_ticket_wb_test.dart`)**:
   - Lệnh: `flutter test test/features/e33_3_support_tickets/scrum_513_support_ticket_wb_test.dart`
   - Kết quả: **2/2 PASS**.
   - Log: `testing/SCRUM-513/evidence/flutter_test_513.log`
3. **Static Analysis (`flutter analyze`)**:
   - Lệnh: `flutter analyze lib/features/e33_3_support_tickets test/features/e33_3_support_tickets/scrum_513_support_ticket_wb_test.dart`
   - Kết quả: **No issues found!**.
   - Log: `testing/SCRUM-513/evidence/flutter_analyze_513.log`

## 3. Danh sách Bug phát hiện
| Mã Bug | Mức độ | Tóm tắt | Trạng thái |
|---|---|---|---|
| [SCRUM-595](https://nhom3qnu.atlassian.net/browse/SCRUM-595) | High | `[E33.3][SupportTicketService]` Chủ cơ sở (`OWNER`) tự phản hồi trên ticket bị gắn sai `senderType=STAFF` và làm sai lệch SLA `firstResponseAt` | To Do (gán Hiếu Vũ Đức) |
| [SCRUM-596](https://nhom3qnu.atlassian.net/browse/SCRUM-596) | Medium | `[E33.3][SupportTicketService]` Không kiểm tra định dạng `attachmentUrls` khi tạo ticket (chấp nhận `javascript:`) | To Do (gán Hiếu Vũ Đức) |

## 4. Kết luận
- Tính SLA theo mức khẩn cấp (`2h/8h/24h/72h`), cách ly theo `businessId`, phân quyền `OWNER` cho `changeStatus` và thống kê ticket quá hạn hoạt động tốt.
- Cần sửa gấp lỗi logic SLA mức High (`SCRUM-595`) và validate `attachmentUrls` (`SCRUM-596`) trước khi đóng Story `SCRUM-471`.
