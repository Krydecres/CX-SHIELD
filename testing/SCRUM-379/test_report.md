# Test Report — SCRUM-379: [E25.1] Kiểm thử tự động link giới thiệu sau khảo sát

- **Mã task Jira:** `SCRUM-379` (`qa-auto`, `Sau-MVP`)
- **Story cha:** `SCRUM-180` (`[E25.1] Link giới thiệu sau khảo sát`)
- **Task code kiểm thử:** `SCRUM-281` (`origin/dev@70bcfeb`)
- **Nhánh kiểm thử:** `test/SCRUM-379-e25-1-referral-auto`
- **Người thực hiện:** Dong Gun Lê Ngô
- **Ngày lập báo cáo:** `09/12/2026`
- **Quy chuẩn áp dụng:** Test Plan CX-SHIELD v2.0 (07/12/2026)

---

## 1. Tổng hợp kết quả

| Chỉ số | Số lượng | Tỷ lệ |
| :--- | :---: | :---: |
| **Tổng số Test Case** | **6** | **100%** |
| **PASS** | **5** | **83.3%** |
| **FAIL** | **1** (`TC-02`) | **16.7%** |
| **BLOCKED** | **0** | **0%** |
| **Bug phát hiện mới** | **1** (`SCRUM-576`) | — |

### Kết quả chạy lệnh thực tế
- Backend Automation (`ReferralE251AutomationTest`): **2/2 PASS** (`BUILD SUCCESS`, xác nhận HTTP 500 trên `IllegalStateException` → `SCRUM-576`) — `evidence/TC-01_TC-02_backend_auto.txt`.
- Backend Regression (`mvnw test`): **609/609 PASS** (`BUILD SUCCESS`, 56.9s) — `evidence/TC-05_backend_regression.txt`.
- Frontend Automation (`scrum_379_referral_automation_test.dart`): **2/2 PASS** (`All tests passed!`) — `evidence/TC-03_TC-04_frontend_auto.txt`.
- Frontend Regression (`flutter test`): **357/357 PASS** (`All tests passed!`, 1m18s) — `evidence/TC-06_frontend_regression.txt`.

---

## 2. Bug đã tạo trên Jira

| Mã Bug Jira | Priority | Trạng thái | Tóm tắt | TC |
| :--- | :---: | :---: | :--- | :---: |
| **`SCRUM-576`** | Medium | `To Do` | `[E25.1][SurveyController] POST /api/v1/surveys/{sessionId}/referral trả HTTP 500 thay vì 409/400 khi phiên khảo sát chưa hoàn thành` | `TC-02` |
