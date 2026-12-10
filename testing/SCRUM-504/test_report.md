# Test Report — SCRUM-504: [E32.3] Kiểm thử mã nguồn phiên đăng nhập và thiết bị

- **Story cha:** SCRUM-468 (`[E32.3] Quản lý Phiên đăng nhập, Thiết bị & Lịch sử Truy cập`)
- **Task code liên quan:** SCRUM-484 (Dev: Hiếu Vũ Đức)
- **Loại kiểm thử:** White-box (`qa-wb`)
- **Nhánh test:** `test/SCRUM-504-e32-3-sessions` (tạo từ `origin/dev@69b1d9a`)
- **Tester:** Dong Gun Lê Ngô
- **Ngày thực hiện:** 10/12/2026

## 1. Tổng hợp kết quả
- **Tổng số test case:** 8
- **Pass:** 6
- **Fail:** 2 (`TC-WB-504-06`, `TC-WB-504-07`)
- **Blocked:** 0
- **Số Bug phát hiện:** 2 (`SCRUM-589`, `SCRUM-590`)

## 2. Kết quả chạy lệnh thực tế
1. **Backend JUnit (`Scrum504LoginSessionsWhiteBoxTest` + `AccountSecurityServiceTest`)**:
   - Lệnh: `.\mvnw.cmd test "-Dtest=Scrum504LoginSessionsWhiteBoxTest,AccountSecurityServiceTest"`
   - Kết quả: **15/15 PASS (`BUILD SUCCESS`)** (`AccountSecurityServiceTest` 8/8, `Scrum504LoginSessionsWhiteBoxTest` 7/7 — trong đó `tc06` & `tc07` chứng minh tái hiện lỗi).
   - Log: `testing/SCRUM-504/evidence/maven_test_504.log`
2. **Frontend Flutter Unit Test (`scrum_504_login_sessions_wb_test.dart`)**:
   - Lệnh: `flutter test test/features/d6_01_account_security/scrum_504_login_sessions_wb_test.dart`
   - Kết quả: **2/2 PASS**.
   - Log: `testing/SCRUM-504/evidence/flutter_test_504.log`
3. **Static Analysis (`flutter analyze`)**:
   - Lệnh: `flutter analyze lib/features/d6_01_account_security test/features/d6_01_account_security/scrum_504_login_sessions_wb_test.dart`
   - Kết quả: **No issues found!**.
   - Log: `testing/SCRUM-504/evidence/flutter_analyze_504.log`

## 3. Danh sách Bug phát hiện
| Mã Bug | Mức độ | Tóm tắt | Trạng thái |
|---|---|---|---|
| [SCRUM-589](https://nhom3qnu.atlassian.net/browse/SCRUM-589) | Medium | `[E32.3][AccountSecurityService]` Cảnh báo đa IP (`anomalyWarning`) báo sai khi một phiên có IP không xác định (`"Không rõ"`) | To Do (gán Hiếu Vũ Đức) |
| [SCRUM-590](https://nhom3qnu.atlassian.net/browse/SCRUM-590) | Medium | `[E32.3][AccountSecurityService]` `revokeOtherSessions()` thu hồi toàn bộ phiên khi thiếu `session_id` thay vì từ chối | To Do (gán Hiếu Vũ Đức) |

## 4. Kết luận
- Luồng đăng ký phiên, tách lịch sử 7 ngày, cách ly theo `user_id`, yêu cầu `aal2` khi bật 2FA và chặn JWT bị thu hồi qua `RevokedSessionInterceptor` hoạt động đúng thiết kế.
- Cần sửa 2 lỗi mức Medium (`SCRUM-589`, `SCRUM-590`) trước khi đóng Story `SCRUM-468`.
