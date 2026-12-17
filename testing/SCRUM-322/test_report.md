# Test Report — SCRUM-322: [E20.1] Kiểm thử tự động nút ghi âm góp ý

- **Mã task Jira:** `SCRUM-322` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-169` (`[E20.1] Nút ghi âm góp ý bằng giọng nói`)
- **Task code kiểm thử:** `SCRUM-262` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-322-e20-1-voice-auto`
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
| **Bug phát hiện mới** | **0** *(đã mở 3 bug mã nguồn ở `SCRUM-320`: `SCRUM-569..571` và lỗi biên dịch `SCRUM-546` trên `dev`)* | — |

### Kết quả chạy lệnh thực tế
- Frontend Automation (`scrum_322_voice_automation_test.dart`): **4/4 PASS** (`All tests passed!`) — `evidence/TC-01_to_TC-04_frontend_auto.txt`.
- Frontend Regression (`flutter test`): **359/359 PASS** (`All tests passed!`, 1m13s) — `evidence/TC-08_frontend_regression.txt`.
- Backend Automation (`FeedbackE201AutomationTest`): **2/2 PASS** (`BUILD SUCCESS`, 29.2s) — `evidence/TC-05_TC-06_backend_auto.txt`.
- Backend Regression (`mvnw test`): **609/609 PASS** (`BUILD SUCCESS`, 51.8s) — `evidence/TC-07_backend_regression.txt`.
