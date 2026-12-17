# Test Report — SCRUM-373: [E19.3] Kiểm thử tự động tích hợp reCAPTCHA v3

- **Mã task Jira:** `SCRUM-373` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-168` (`[E19.3] Tích hợp reCAPTCHA v3`)
- **Task code kiểm thử:** `SCRUM-279` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-373-e19-3-recaptcha-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **5** | **100%** |
| **PASS** | **5** | **100%** |
| **FAIL** | **0** | **0%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **0** *(tái hiện lỗi biên dịch có sẵn `SCRUM-546` trên `dev`)* | — |

### Kết quả chạy lệnh thực tế
- Backend Automation (`RecaptchaE193AutomationTest` + `RecaptchaServiceTest`): **12/12 PASS** (`BUILD SUCCESS`) — `evidence/TC-01_TC-02_backend_auto.txt`.
- Backend Regression (`mvnw test`): **609/609 PASS** (`BUILD SUCCESS`, 1m05s) — `evidence/TC-04_backend_regression.txt`.
- Frontend Automation (`scrum_373_recaptcha_automation_test.dart`): **1/1 PASS** (`All tests passed!`) — `evidence/TC-03_frontend_auto.txt`.
- Frontend Regression (`flutter test`): **356/356 PASS** (`All tests passed!`, 1m18s) — `evidence/TC-05_frontend_regression.txt`.
