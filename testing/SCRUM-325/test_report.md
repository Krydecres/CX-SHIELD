# Test Report — SCRUM-325: [E20.2] Kiểm thử tự động chuyển giọng nói thành chữ

- **Mã task Jira:** `SCRUM-325` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-170` (`[E20.2] Chuyển giọng nói thành chữ (STT)`)
- **Task code kiểm thử:** `SCRUM-263` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-325-e20-2-stt-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **8** | **100%** |
| **PASS** | **8** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **0** *(đã ghi nhận `SCRUM-572` từ `SCRUM-323` và lỗi biên dịch `SCRUM-546` trên `dev`)* | — |

### Kết quả chạy lệnh thực tế
- Backend Automation (`FeedbackE202SttAutomationTest`): **3/3 PASS** (`BUILD SUCCESS`, 45.9s) — `evidence/TC-01_to_TC-03_backend_auto.txt`.
- Backend Regression (`mvnw test`): **610/610 PASS** (`BUILD SUCCESS`, 1m34s) — `evidence/TC-07_backend_regression.txt`.
- Frontend Automation (`scrum_325_stt_automation_test.dart`): **3/3 PASS** (`All tests passed!`) — `evidence/TC-04_to_TC-06_frontend_auto.txt`.
- Frontend Regression (`flutter test`): **358/358 PASS** (`All tests passed!`, 1m24s) — `evidence/TC-08_frontend_regression.txt`.
